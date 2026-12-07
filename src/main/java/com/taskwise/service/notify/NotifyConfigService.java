package com.taskwise.service.notify;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.BaseEntity;
import com.taskwise.domain.NotifyRule;
import com.taskwise.domain.NotifyRuleChannel;
import com.taskwise.domain.NotifyRuleEvent;
import com.taskwise.domain.NotifyRuleObject;
import com.taskwise.domain.NotifyRuleRole;
import com.taskwise.domain.NotifyTemplate;
import com.taskwise.repo.NotifyRuleChannelRepository;
import com.taskwise.repo.NotifyRuleEventRepository;
import com.taskwise.repo.NotifyRuleObjectRepository;
import com.taskwise.repo.NotifyRuleRepository;
import com.taskwise.repo.NotifyRuleRoleRepository;
import com.taskwise.repo.NotifyTemplateRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通知规则与通知模板配置(需求 25.1-25.9)。所有读写均需 PROJECT_CONFIG 权限;
 * 任何校验失败都发生在写入之前,已保存配置保持不变。
 * Webhook Secret 以 AES-GCM 加密后存储,{@link ChannelView} 不含 Secret,只告知是否已配置。
 */
@Service
public class NotifyConfigService {

    /** TASK 的状态为固定枚举,不在 STATUS 表中。 */
    public static final Set<String> TASK_STATUS_CODES = Set.of("TODO", "IN_PROGRESS", "BLOCKED", "DONE",
            "CANCELLED", "PARENT_CHANGING", "CHANGE_PENDING_CONFIRM");
    public static final int STATUS_CODE_MAX = 50;
    public static final int SUBJECT_MAX = 500;
    private static final String WEBHOOK = "WEBHOOK";
    private static final String STATUS_CHANGE = "STATUS_CHANGE";

    public record EventInput(String eventType, String toStatus) {
    }

    public record ChannelInput(String channelType, Long templateId, String webhookUrl, String webhookSecret) {
    }

    /** 规则保存请求。webhookSecret 为 null 表示保持原值,空串表示清除,其余为新明文。 */
    public record RuleInput(String name, boolean requesterFlag, boolean enabled, List<String> objects,
            List<EventInput> events, List<String> roles, List<ChannelInput> channels) {
    }

    /** 渠道查询视图:不含 Secret 明文或密文。 */
    public record ChannelView(String channelType, Long templateId, String webhookUrl, boolean secretConfigured) {
    }

    public record RuleView(NotifyRule rule, List<String> objects, List<EventInput> events, List<String> roles,
            List<ChannelView> channels) {
    }

    private final NotifyRuleRepository rules;
    private final NotifyRuleObjectRepository ruleObjects;
    private final NotifyRuleEventRepository ruleEvents;
    private final NotifyRuleRoleRepository ruleRoles;
    private final NotifyRuleChannelRepository ruleChannels;
    private final NotifyTemplateRepository templates;
    private final StatusRepository statuses;
    private final NotifySecretCipher cipher;
    private final PermissionChecker permissions;

    public NotifyConfigService(NotifyRuleRepository rules, NotifyRuleObjectRepository ruleObjects,
            NotifyRuleEventRepository ruleEvents, NotifyRuleRoleRepository ruleRoles,
            NotifyRuleChannelRepository ruleChannels, NotifyTemplateRepository templates,
            StatusRepository statuses, NotifySecretCipher cipher, PermissionChecker permissions) {
        this.rules = rules;
        this.ruleObjects = ruleObjects;
        this.ruleEvents = ruleEvents;
        this.ruleRoles = ruleRoles;
        this.ruleChannels = ruleChannels;
        this.templates = templates;
        this.statuses = statuses;
        this.cipher = cipher;
        this.permissions = permissions;
    }

    // ---------------------------------------------------------------- 规则

    @Transactional
    public RuleView createRule(Operator operator, Long projectId, RuleInput input) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        Normalized n = validate(projectId, null, input, Map.of());
        NotifyRule rule;
        try {
            rule = rules.saveAndFlush(new NotifyRule(projectId, input.name(), input.requesterFlag(),
                    input.enabled()));
        } catch (DataIntegrityViolationException e) {
            throw duplicateRule(input.name());
        }
        writeChildren(rule.getNotifyRuleId(), n);
        return view(rule, n);
    }

    @Transactional
    public RuleView updateRule(Operator operator, Long ruleId, RuleInput input, Long rowVersion) {
        NotifyRule rule = getRuleEntity(ruleId);
        permissions.requireProjectPermission(operator, rule.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(rule, rowVersion);
        List<NotifyRuleChannel> oldChannels = ruleChannels.findByNotifyRuleId(ruleId);
        Map<String, String> oldSecrets = new HashMap<>();
        for (NotifyRuleChannel c : oldChannels) {
            if (c.getNotifyWebhookSecret() != null) {
                oldSecrets.put(c.getNotifyChannelType(), c.getNotifyWebhookSecret());
            }
        }
        Normalized n = validate(rule.getProjectId(), ruleId, input, oldSecrets);
        rule.setNotifyRuleName(input.name());
        rule.setNotifyRuleRequesterFlag(input.requesterFlag());
        rule.setNotifyRuleEnabledFlag(input.enabled());
        NotifyRule saved;
        try {
            saved = rules.saveAndFlush(rule);
        } catch (DataIntegrityViolationException e) {
            throw duplicateRule(input.name());
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
        removeChildren(ruleId);
        writeChildren(ruleId, n);
        return view(saved, n);
    }

    /** 启用或停用规则。启用时校验对象、场景、接收角色(或发起人)、渠道齐全(需求 25.2)。 */
    @Transactional
    public NotifyRule setEnabled(Operator operator, Long ruleId, boolean enabled) {
        NotifyRule rule = getRuleEntity(ruleId);
        permissions.requireProjectPermission(operator, rule.getProjectId(), PermissionCode.PROJECT_CONFIG);
        if (enabled) {
            List<String> missing = NotifyRuleValidator.missingForEnable(
                    ruleObjects.findByNotifyRuleId(ruleId).size(), ruleEvents.findByNotifyRuleId(ruleId).size(),
                    ruleRoles.findByNotifyRuleId(ruleId).size(), rule.isNotifyRuleRequesterFlag(),
                    ruleChannels.findByNotifyRuleId(ruleId).size());
            requireNoneMissing(missing);
        }
        rule.setNotifyRuleEnabledFlag(enabled);
        try {
            return rules.saveAndFlush(rule);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    @Transactional
    public void deleteRule(Operator operator, Long ruleId) {
        NotifyRule rule = getRuleEntity(ruleId);
        permissions.requireProjectPermission(operator, rule.getProjectId(), PermissionCode.PROJECT_CONFIG);
        removeChildren(ruleId);
        rule.markDeleted();
        rules.saveAndFlush(rule);
    }

    @Transactional(readOnly = true)
    public RuleView getRule(Operator operator, Long ruleId) {
        NotifyRule rule = getRuleEntity(ruleId);
        permissions.requireProjectPermission(operator, rule.getProjectId(), PermissionCode.PROJECT_CONFIG);
        return loadView(rule);
    }

    @Transactional(readOnly = true)
    public List<RuleView> listRules(Operator operator, Long projectId) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        List<RuleView> out = new ArrayList<>();
        for (NotifyRule r : rules.findByProjectIdOrderByNotifyRuleIdAsc(projectId)) {
            out.add(loadView(r));
        }
        return out;
    }

    // ---------------------------------------------------------------- 模板

    @Transactional
    public NotifyTemplate createTemplate(Operator operator, Long projectId, String name, String channelType,
            String subject, String body) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        String normSubject = validateTemplate(projectId, null, name, channelType, subject, body);
        try {
            return templates.saveAndFlush(new NotifyTemplate(projectId, name, channelType, normSubject, body));
        } catch (DataIntegrityViolationException e) {
            throw duplicateTemplate(name);
        }
    }

    @Transactional
    public NotifyTemplate updateTemplate(Operator operator, Long templateId, String name, String channelType,
            String subject, String body, Long rowVersion) {
        NotifyTemplate t = getTemplate(templateId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(t, rowVersion);
        String normSubject = validateTemplate(t.getProjectId(), templateId, name, channelType, subject, body);
        if (!channelType.equals(t.getNotifyChannelType())) {
            List<NotifyRuleChannel> refs = ruleChannels.findByNotifyTemplateId(templateId);
            if (!refs.isEmpty()) {
                throw new ValidationFailedException("模板已被通知规则引用,不能修改渠道,否则与规则渠道 "
                        + t.getNotifyChannelType() + " 不一致: " + ruleNames(refs), "notifyChannelType");
            }
        }
        t.setNotifyTemplateName(name);
        t.setNotifyChannelType(channelType);
        t.setNotifyTemplateSubject(normSubject);
        t.setNotifyTemplateBody(body);
        try {
            return templates.saveAndFlush(t);
        } catch (DataIntegrityViolationException e) {
            throw duplicateTemplate(name);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    /** 被至少 1 条规则引用的模板拒绝删除,并列出引用规则(需求 25.8)。 */
    @Transactional
    public void deleteTemplate(Operator operator, Long templateId) {
        NotifyTemplate t = getTemplate(templateId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        List<NotifyRuleChannel> refs = ruleChannels.findByNotifyTemplateId(templateId);
        if (!refs.isEmpty()) {
            List<String> names = referencingRuleNames(refs);
            throw new ValidationFailedException("模板被通知规则引用,不能删除: " + String.join("、", names),
                    "notifyTemplateId").with("ruleNames", names);
        }
        t.markDeleted();
        templates.saveAndFlush(t);
    }

    @Transactional(readOnly = true)
    public NotifyTemplate getTemplate(Operator operator, Long templateId) {
        NotifyTemplate t = getTemplate(templateId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        return t;
    }

    @Transactional(readOnly = true)
    public List<NotifyTemplate> listTemplates(Operator operator, Long projectId) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        return templates.findByProjectIdOrderByNotifyTemplateIdAsc(projectId);
    }

    // ---------------------------------------------------------------- 内部:规则校验

    /** 校验并规范化后的输入。channels 中的 secret 已是密文或 null。 */
    private record Normalized(List<String> objects, List<EventInput> events, List<String> roles,
            List<NormChannel> channels) {
    }

    private record NormChannel(String channelType, Long templateId, String url, String encryptedSecret) {
    }

    private Normalized validate(Long projectId, Long selfRuleId, RuleInput in, Map<String, String> oldSecrets) {
        if (in == null) {
            throw new ValidationFailedException("请求不能为空", "rule");
        }
        String nameProblem = NotifyRuleValidator.nameProblem(in.name());
        if (nameProblem != null) {
            throw new ValidationFailedException("NOTIFY_RULE_NAME " + nameProblem, "notifyRuleName");
        }
        rules.findByProjectIdAndNotifyRuleName(projectId, in.name()).ifPresent(existing -> {
            if (!existing.getNotifyRuleId().equals(selfRuleId)) {
                throw duplicateRule(in.name());
            }
        });

        List<String> objects = distinct(in.objects());
        List<String> badObjects = NotifyRuleValidator.illegalObjects(objects);
        if (!badObjects.isEmpty()) {
            throw new ValidationFailedException("通知对象非法: " + String.join("、", badObjects),
                    "notifyObjectType").with("illegalObjects", badObjects);
        }
        List<String> roles = distinct(in.roles());
        List<String> badRoles = NotifyRuleValidator.illegalRoles(roles);
        if (!badRoles.isEmpty()) {
            throw new ValidationFailedException("接收责任角色非法: " + String.join("、", badRoles), "raciRole")
                    .with("illegalRoles", badRoles);
        }
        List<EventInput> events = normalizeEvents(projectId, in.events(), objects);
        List<NormChannel> channels = normalizeChannels(projectId, in.channels(), oldSecrets);

        if (in.enabled()) {
            requireNoneMissing(NotifyRuleValidator.missingForEnable(objects.size(), events.size(), roles.size(),
                    in.requesterFlag(), channels.size()));
        }
        return new Normalized(objects, events, roles, channels);
    }

    private List<EventInput> normalizeEvents(Long projectId, List<EventInput> raw, List<String> objects) {
        List<EventInput> events = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<String> types = new ArrayList<>();
        for (EventInput e : raw == null ? List.<EventInput>of() : raw) {
            types.add(e == null ? null : e.eventType());
        }
        List<String> badTypes = NotifyRuleValidator.illegalEvents(types);
        if (!badTypes.isEmpty()) {
            throw new ValidationFailedException("通知场景非法: " + String.join("、", badTypes), "notifyEventType")
                    .with("illegalEvents", badTypes);
        }
        for (EventInput e : raw == null ? List.<EventInput>of() : raw) {
            String toStatus = e.toStatus() == null ? "" : e.toStatus();
            if (!toStatus.isEmpty()) {
                if (!STATUS_CHANGE.equals(e.eventType())) {
                    throw new ValidationFailedException("仅 STATUS_CHANGE 场景可配置目标状态码: " + toStatus,
                            "notifyEventToStatus");
                }
                if (toStatus.length() > STATUS_CODE_MAX || !definedForAnyObject(projectId, objects, toStatus)) {
                    throw new ValidationFailedException("目标状态码非法,不是所选对象在本项目已定义的状态码: " + toStatus,
                            "notifyEventToStatus").with("illegalStatusCode", toStatus);
                }
            }
            if (!seen.add(e.eventType() + "|" + toStatus)) {
                throw new ValidationFailedException("通知场景重复: " + e.eventType()
                        + (toStatus.isEmpty() ? "" : "(" + toStatus + ")"), "notifyEventType");
            }
            events.add(new EventInput(e.eventType(), toStatus));
        }
        return events;
    }

    private boolean definedForAnyObject(Long projectId, List<String> objects, String code) {
        for (String object : objects) {
            if ("TASK".equals(object)) {
                if (TASK_STATUS_CODES.contains(code)) {
                    return true;
                }
            } else if (statuses.findByProjectIdAndStatusObjectTypeAndStatusCode(projectId, object, code)
                    .isPresent()) {
                return true;
            }
        }
        return false;
    }

    private List<NormChannel> normalizeChannels(Long projectId, List<ChannelInput> raw,
            Map<String, String> oldSecrets) {
        List<ChannelInput> list = raw == null ? List.of() : raw;
        List<String> types = new ArrayList<>();
        for (ChannelInput c : list) {
            types.add(c == null ? null : c.channelType());
        }
        List<String> badTypes = NotifyRuleValidator.illegalChannels(types);
        if (!badTypes.isEmpty()) {
            throw new ValidationFailedException("通知渠道非法: " + String.join("、", badTypes), "notifyChannelType")
                    .with("illegalChannels", badTypes);
        }
        Set<String> seen = new HashSet<>();
        List<NormChannel> out = new ArrayList<>();
        for (ChannelInput c : list) {
            if (!seen.add(c.channelType())) {
                throw new ValidationFailedException("同一渠道只能关联 1 个模板,渠道冲突: " + c.channelType(),
                        "notifyChannelType").with("conflictChannel", c.channelType());
            }
            NotifyTemplate t = c.templateId() == null ? null : templates.findById(c.templateId()).orElse(null);
            if (t == null || !projectId.equals(t.getProjectId())) {
                throw new ReferentialIntegrityException("渠道 " + c.channelType() + " 的模板不存在或不属于本项目: "
                        + c.templateId(), "notifyTemplateId");
            }
            if (!c.channelType().equals(t.getNotifyChannelType())) {
                throw new ValidationFailedException("渠道 " + c.channelType() + " 与所关联模板的渠道 "
                        + t.getNotifyChannelType() + " 不一致", "notifyChannelType")
                        .with("conflictChannel", c.channelType());
            }
            if (WEBHOOK.equals(c.channelType())) {
                String problem = NotifyRuleValidator.webhookUrlProblem(c.webhookUrl());
                if (problem != null) {
                    throw new ValidationFailedException(problem, "notifyWebhookUrl");
                }
                String encrypted;
                if (c.webhookSecret() == null) {
                    encrypted = oldSecrets.get(WEBHOOK);
                } else if (c.webhookSecret().isEmpty()) {
                    encrypted = null;
                } else {
                    encrypted = cipher.encrypt(c.webhookSecret());
                }
                out.add(new NormChannel(c.channelType(), c.templateId(), c.webhookUrl(), encrypted));
            } else {
                boolean hasUrl = c.webhookUrl() != null && !c.webhookUrl().isBlank();
                boolean hasSecret = c.webhookSecret() != null && !c.webhookSecret().isEmpty();
                if (hasUrl || hasSecret) {
                    throw new ValidationFailedException("仅 WEBHOOK 渠道可配置 URL 与 Secret,渠道: "
                            + c.channelType(), "notifyWebhookUrl");
                }
                out.add(new NormChannel(c.channelType(), c.templateId(), null, null));
            }
        }
        return out;
    }

    private void writeChildren(Long ruleId, Normalized n) {
        for (String o : n.objects()) {
            ruleObjects.saveAndFlush(new NotifyRuleObject(ruleId, o));
        }
        for (EventInput e : n.events()) {
            ruleEvents.saveAndFlush(new NotifyRuleEvent(ruleId, e.eventType(), e.toStatus()));
        }
        for (String r : n.roles()) {
            ruleRoles.saveAndFlush(new NotifyRuleRole(ruleId, r));
        }
        for (NormChannel c : n.channels()) {
            ruleChannels.saveAndFlush(new NotifyRuleChannel(ruleId, c.channelType(), c.templateId(), c.url(),
                    c.encryptedSecret()));
        }
    }

    private void removeChildren(Long ruleId) {
        for (NotifyRuleObject x : ruleObjects.findByNotifyRuleId(ruleId)) {
            x.markDeleted();
            ruleObjects.saveAndFlush(x);
        }
        for (NotifyRuleEvent x : ruleEvents.findByNotifyRuleId(ruleId)) {
            x.markDeleted();
            ruleEvents.saveAndFlush(x);
        }
        for (NotifyRuleRole x : ruleRoles.findByNotifyRuleId(ruleId)) {
            x.markDeleted();
            ruleRoles.saveAndFlush(x);
        }
        for (NotifyRuleChannel x : ruleChannels.findByNotifyRuleId(ruleId)) {
            x.markDeleted();
            ruleChannels.saveAndFlush(x);
        }
    }

    private RuleView view(NotifyRule rule, Normalized n) {
        List<ChannelView> cv = new ArrayList<>();
        for (NormChannel c : n.channels()) {
            cv.add(new ChannelView(c.channelType(), c.templateId(), c.url(), c.encryptedSecret() != null));
        }
        return new RuleView(rule, n.objects(), n.events(), n.roles(), cv);
    }

    private RuleView loadView(NotifyRule rule) {
        Long id = rule.getNotifyRuleId();
        List<String> objects = new ArrayList<>();
        for (NotifyRuleObject o : ruleObjects.findByNotifyRuleId(id)) {
            objects.add(o.getNotifyObjectType());
        }
        List<EventInput> events = new ArrayList<>();
        for (NotifyRuleEvent e : ruleEvents.findByNotifyRuleId(id)) {
            events.add(new EventInput(e.getNotifyEventType(), e.getNotifyEventToStatus()));
        }
        List<String> roles = new ArrayList<>();
        for (NotifyRuleRole r : ruleRoles.findByNotifyRuleId(id)) {
            roles.add(r.getRaciRole());
        }
        List<ChannelView> channels = new ArrayList<>();
        for (NotifyRuleChannel c : ruleChannels.findByNotifyRuleId(id)) {
            channels.add(new ChannelView(c.getNotifyChannelType(), c.getNotifyTemplateId(), c.getNotifyWebhookUrl(),
                    c.getNotifyWebhookSecret() != null));
        }
        return new RuleView(rule, objects, events, roles, channels);
    }

    // ---------------------------------------------------------------- 内部:模板校验

    /** 返回规范化后的主题(WEBHOOK 为 null)。 */
    private String validateTemplate(Long projectId, Long selfId, String name, String channelType, String subject,
            String body) {
        String nameProblem = NotifyRuleValidator.nameProblem(name);
        if (nameProblem != null) {
            throw new ValidationFailedException("NOTIFY_TEMPLATE_NAME " + nameProblem, "notifyTemplateName");
        }
        templates.findByProjectIdAndNotifyTemplateName(projectId, name).ifPresent(existing -> {
            if (!existing.getNotifyTemplateId().equals(selfId)) {
                throw duplicateTemplate(name);
            }
        });
        if (channelType == null || !NotifyRuleValidator.CHANNEL_TYPES.contains(channelType)) {
            throw new ValidationFailedException("通知渠道非法: " + channelType, "notifyChannelType");
        }
        if (body == null || body.isBlank()) {
            throw new ValidationFailedException("NOTIFY_TEMPLATE_BODY 不能为空", "notifyTemplateBody");
        }
        String normSubject = subject;
        if (WEBHOOK.equals(channelType)) {
            if (subject != null && !subject.isBlank()) {
                throw new ValidationFailedException("WEBHOOK 模板的主题必须为空", "notifyTemplateSubject");
            }
            normSubject = null;
        } else if (subject != null && subject.length() > SUBJECT_MAX) {
            throw new ValidationFailedException("NOTIFY_TEMPLATE_SUBJECT 超过 " + SUBJECT_MAX + " 个字符",
                    "notifyTemplateSubject");
        }
        List<String> illegal = NotifyPlaceholders.illegal(normSubject, body);
        if (!illegal.isEmpty()) {
            throw new ValidationFailedException("模板包含非法占位符: " + String.join("、", illegal),
                    "notifyTemplateBody").with("illegalPlaceholders", illegal);
        }
        return normSubject;
    }

    // ---------------------------------------------------------------- 内部:通用

    private NotifyRule getRuleEntity(Long ruleId) {
        return rules.findById(ruleId)
                .orElseThrow(() -> new ReferentialIntegrityException("通知规则不存在", "notifyRuleId"));
    }

    private NotifyTemplate getTemplate(Long templateId) {
        return templates.findById(templateId)
                .orElseThrow(() -> new ReferentialIntegrityException("通知模板不存在", "notifyTemplateId"));
    }

    private List<String> referencingRuleNames(List<NotifyRuleChannel> refs) {
        Set<Long> ruleIds = new LinkedHashSet<>();
        for (NotifyRuleChannel c : refs) {
            ruleIds.add(c.getNotifyRuleId());
        }
        List<String> names = new ArrayList<>();
        for (NotifyRule r : rules.findByNotifyRuleIdIn(ruleIds)) {
            names.add(r.getNotifyRuleName());
        }
        return names;
    }

    private String ruleNames(List<NotifyRuleChannel> refs) {
        return String.join("、", referencingRuleNames(refs));
    }

    private static List<String> distinct(List<String> values) {
        return values == null ? new ArrayList<>() : new ArrayList<>(new LinkedHashSet<>(values));
    }

    private static void requireNoneMissing(List<String> missing) {
        if (!missing.isEmpty()) {
            throw new ValidationFailedException("通知规则缺少必需项,不能启用: " + String.join("、", missing),
                    "notifyRuleEnabledFlag").with("missing", missing);
        }
    }

    private static void requireVersion(BaseEntity stored, Long submitted) {
        if (submitted == null || !submitted.equals(stored.getRowVersion())) {
            throw new OptimisticLockConflictException(OptimisticLockTranslator.MESSAGE);
        }
    }

    private static DuplicateKeyException duplicateRule(String name) {
        return new DuplicateKeyException("同一项目内 NOTIFY_RULE_NAME 重复: " + name, "notifyRuleName", name);
    }

    private static DuplicateKeyException duplicateTemplate(String name) {
        return new DuplicateKeyException("同一项目内 NOTIFY_TEMPLATE_NAME 重复: " + name, "notifyTemplateName", name);
    }
}
