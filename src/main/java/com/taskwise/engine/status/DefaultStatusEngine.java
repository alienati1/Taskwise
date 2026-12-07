package com.taskwise.engine.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.common.exception.DomainException;
import com.taskwise.common.exception.InvalidTransitionException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.StatusTransitionFailedException;
import com.taskwise.common.exception.TransitionRuleViolationException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.ProjectMember;
import com.taskwise.domain.Status;
import com.taskwise.domain.StatusLog;
import com.taskwise.domain.StatusTransition;
import com.taskwise.domain.StatusTransitionRole;
import com.taskwise.domain.StatusTransitionRule;
import com.taskwise.engine.status.StatusSubjectAccess.SubjectState;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.repo.StatusLogRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.repo.StatusTransitionRepository;
import com.taskwise.repo.StatusTransitionRoleRepository;
import com.taskwise.repo.StatusTransitionRuleRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 状态流转引擎实现。{@link #execute} 在单个事务内完成:白名单查找、权限与角色校验、流转条件校验、
 * 状态与关闭字段更新、Status_Log 写入。任一步抛出异常都会回滚,对象与日志保持流转前的状态。
 */
@Service
public class DefaultStatusEngine implements StatusEngine {

    static final String CATEGORY_DONE = "DONE";
    static final String ROLE_RESPONSIBLE = "RESPONSIBLE";
    static final String ROLE_ACCOUNTABLE = "ACCOUNTABLE";
    static final String AUTO_COMPLETED_REASON = "COMPLETED";
    static final int BUG_CLOSE_REASON_MAX = 255;
    static final int REMARK_MAX = 500;

    static final String RULE_REQUIRE_FIELD = "REQUIRE_FIELD";
    static final String RULE_REQUIRE_RESPONSIBLE = "REQUIRE_RESPONSIBLE";
    static final String RULE_REQUIRE_ACCOUNTABLE = "REQUIRE_ACCOUNTABLE";
    static final String RULE_REQUIRE_CHILDREN_DONE = "REQUIRE_CHILDREN_DONE";
    static final String RULE_REQUIRE_NO_OPEN_BUG = "REQUIRE_NO_OPEN_BUG";

    private static final Set<DomainObjectType> SUPPORTED = EnumSet.of(DomainObjectType.TICKET,
            DomainObjectType.REQUIREMENT, DomainObjectType.STORY, DomainObjectType.BUG);

    private final StatusRepository statuses;
    private final StatusTransitionRepository transitions;
    private final StatusTransitionRuleRepository rules;
    private final StatusTransitionRoleRepository roles;
    private final RaciRepository raci;
    private final ProjectMemberRepository members;
    private final PermissionChecker permissions;
    private final StatusSubjectAccess subjects;
    private final StatusLogRepository statusLogs;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public DefaultStatusEngine(StatusRepository statuses, StatusTransitionRepository transitions,
            StatusTransitionRuleRepository rules, StatusTransitionRoleRepository roles, RaciRepository raci,
            ProjectMemberRepository members, PermissionChecker permissions, StatusSubjectAccess subjects,
            StatusLogRepository statusLogs, ApplicationEventPublisher events, Clock clock) {
        this.statuses = statuses;
        this.transitions = transitions;
        this.rules = rules;
        this.roles = roles;
        this.raci = raci;
        this.members = members;
        this.permissions = permissions;
        this.subjects = subjects;
        this.statusLogs = statusLogs;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TransitionResult execute(DomainObjectType type, long objectId, long projectId, String toStatusCode,
            Operator operator, TransitionInput input) {
        requireSupported(type);
        TransitionInput in = input == null ? TransitionInput.none() : input;

        SubjectState state = subjects.load(type, objectId)
                .orElseThrow(() -> new ValidationFailedException("对象不存在: " + type + "#" + objectId, "objectId"));
        if (state.projectId() != projectId) {
            throw new ValidationFailedException("对象不属于该项目", "projectId");
        }
        Status from = statuses.findById(state.statusId()).orElseThrow(() -> new InvalidTransitionException(
                "对象当前状态不存在", String.valueOf(state.statusId()), toStatusCode));
        Status to = statuses
                .findByProjectIdAndStatusObjectTypeAndStatusCode(projectId, type.name(), toStatusCode)
                .filter(Status::isStatusEnabledFlag)
                .orElseThrow(() -> new InvalidTransitionException(
                        "目标状态不存在或已停用: " + toStatusCode, from.getStatusCode(), toStatusCode));
        StatusTransition transition = transitions
                .findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(projectId, type.name(),
                        from.getStatusId(), to.getStatusId())
                .orElseThrow(() -> new InvalidTransitionException(
                        "不允许从 " + from.getStatusCode() + " 流转到 " + toStatusCode,
                        from.getStatusCode(), toStatusCode));

        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_EDIT);
        if (!roleAllowed(transition, operator.userId(), projectId)) {
            throw new PermissionDeniedException("角色不符:当前用户的项目角色不在该流转允许的角色之内",
                    "STATUS_TRANSITION_ROLE");
        }

        boolean fromDone = CATEGORY_DONE.equals(from.getStatusCategory());
        boolean toDone = CATEGORY_DONE.equals(to.getStatusCategory());
        boolean storyAcceptance = type == DomainObjectType.STORY && toDone && !fromDone
                && "IN_TEST".equals(from.getStatusCode()) && "ACCEPTED".equals(to.getStatusCode());
        String requestedReason = storyAcceptance ? AUTO_COMPLETED_REASON : blankToNull(in.closeReason());

        checkRules(transition, type, objectId, state, requestedReason);

        boolean writeClose = toDone && state.closeTime() == null;
        if (type == DomainObjectType.BUG && toDone && !fromDone && writeClose) {
            if (requestedReason == null) {
                throw new ValidationFailedException("关闭缺陷必须提供关闭原因", "closeReason");
            }
            if (requestedReason.length() > BUG_CLOSE_REASON_MAX) {
                throw new ValidationFailedException(
                        "缺陷关闭原因长度不能超过 " + BUG_CLOSE_REASON_MAX + " 个字符", "closeReason");
            }
        }
        if (in.remark() != null && in.remark().length() > REMARK_MAX) {
            throw new ValidationFailedException("备注长度不能超过 " + REMARK_MAX + " 个字符", "remark");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime closeTime = state.closeTime();
        String closeReason = state.closeReason();
        if (toDone) {
            if (writeClose) {
                closeTime = now;
                closeReason = requestedReason;
            }
        } else if (fromDone) {
            closeTime = null;
            closeReason = null;
        }

        try {
            subjects.updateStatus(type, objectId, from.getStatusId(), to.getStatusId(), closeTime, closeReason,
                    operator.userId(), now);
            statusLogs.save(new StatusLog(type.name(), objectId, from.getStatusCode(), to.getStatusCode(),
                    in.remark(), projectId));
        } catch (DomainException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new StatusTransitionFailedException("状态流转失败,变更已回滚", e);
        }

        events.publishEvent(new StatusChangedEvent(type.name(), objectId, projectId, from.getStatusCode(),
                to.getStatusCode(), operator.userId(), now));
        return new TransitionResult(type, objectId, from.getStatusId(), to.getStatusId(),
                from.getStatusCode(), to.getStatusCode(), closeTime, closeReason);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canTransition(DomainObjectType type, long fromStatusId, long toStatusId, Operator operator) {
        if (type == null || !SUPPORTED.contains(type) || operator == null) {
            return false;
        }
        Optional<Status> from = statuses.findById(fromStatusId);
        Optional<Status> to = statuses.findById(toStatusId);
        if (from.isEmpty() || to.isEmpty()) {
            return false;
        }
        Long projectId = from.get().getProjectId();
        if (!type.name().equals(from.get().getStatusObjectType())
                || !type.name().equals(to.get().getStatusObjectType())
                || !projectId.equals(to.get().getProjectId()) || !to.get().isStatusEnabledFlag()) {
            return false;
        }
        Optional<StatusTransition> transition = transitions
                .findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(projectId, type.name(),
                        fromStatusId, toStatusId);
        return transition.isPresent()
                && permissions.hasProjectPermission(operator.userId(), projectId, PermissionCode.PROJECT_EDIT)
                && roleAllowed(transition.get(), operator.userId(), projectId);
    }

    private boolean roleAllowed(StatusTransition transition, long userId, long projectId) {
        List<StatusTransitionRole> allowed = roles.findByStatusTransitionId(transition.getStatusTransitionId());
        if (allowed == null || allowed.isEmpty()) {
            return true;
        }
        Optional<ProjectMember> member = members.findByProjectIdAndUserId(projectId, userId);
        return member.isPresent() && allowed.stream().anyMatch(r -> r.getRoleId().equals(member.get().getRoleId()));
    }

    private void checkRules(StatusTransition transition, DomainObjectType type, long objectId, SubjectState state,
            String requestedReason) {
        List<StatusTransitionRule> enabled = rules.findByStatusTransitionId(transition.getStatusTransitionId())
                .stream()
                .filter(StatusTransitionRule::isEnabledFlag)
                .sorted(Comparator.comparing(StatusTransitionRule::getStatusTransitionRuleId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (StatusTransitionRule rule : enabled) {
            String detail = unmetDetail(rule, type, objectId, state, requestedReason);
            if (detail != null) {
                String message = rule.getErrorMsg() != null && !rule.getErrorMsg().isBlank()
                        ? rule.getErrorMsg()
                        : "流转条件不满足:" + rule.getRuleType() + "(" + detail + ")";
                throw new TransitionRuleViolationException(message, rule.getRuleType());
            }
        }
    }

    /** 条件满足返回 null,否则返回用于默认提示的条件说明。 */
    private String unmetDetail(StatusTransitionRule rule, DomainObjectType type, long objectId, SubjectState state,
            String requestedReason) {
        String ruleType = rule.getRuleType();
        if (RULE_REQUIRE_FIELD.equals(ruleType)) {
            JsonNode param = rule.getRuleParam();
            String field = param != null && param.hasNonNull("field") ? param.get("field").asText() : null;
            if (field == null || field.isBlank()) {
                throw new ValidationFailedException("REQUIRE_FIELD 条件缺少 field 参数", "field");
            }
            Object value;
            if (field.equals(subjects.closeReasonColumn(type))) {
                value = requestedReason != null ? requestedReason : state.closeReason();
            } else {
                value = subjects.fieldValue(type, objectId, field);
            }
            return isEmpty(value) ? "必填字段 " + field + " 未填写" : null;
        }
        if (RULE_REQUIRE_RESPONSIBLE.equals(ruleType)) {
            return raci.findByObjectTypeAndObjectIdAndRole(type.name(), objectId, ROLE_RESPONSIBLE).isEmpty()
                    ? "缺少 RESPONSIBLE" : null;
        }
        if (RULE_REQUIRE_ACCOUNTABLE.equals(ruleType)) {
            return raci.findByObjectTypeAndObjectIdAndRole(type.name(), objectId, ROLE_ACCOUNTABLE).isEmpty()
                    ? "缺少 ACCOUNTABLE" : null;
        }
        if (RULE_REQUIRE_CHILDREN_DONE.equals(ruleType)) {
            return subjects.countUnfinishedChildren(type, objectId) > 0 ? "存在未完成的子对象" : null;
        }
        if (RULE_REQUIRE_NO_OPEN_BUG.equals(ruleType)) {
            return type == DomainObjectType.STORY && subjects.countOpenBugs(objectId) > 0
                    ? "存在未关闭的缺陷" : null;
        }
        return "未知条件类型";
    }

    private static boolean isEmpty(Object value) {
        return value == null || (value instanceof CharSequence cs && cs.toString().isBlank());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static void requireSupported(DomainObjectType type) {
        if (type == null || !SUPPORTED.contains(type)) {
            throw new ValidationFailedException("该对象类型不使用可配置状态流转: " + type, "objectType");
        }
    }
}
