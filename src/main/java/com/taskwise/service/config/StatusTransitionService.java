package com.taskwise.service.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Project;
import com.taskwise.domain.ProjectRole;
import com.taskwise.domain.Status;
import com.taskwise.domain.StatusTransition;
import com.taskwise.domain.StatusTransitionRole;
import com.taskwise.domain.StatusTransitionRule;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.repo.StatusTransitionRepository;
import com.taskwise.repo.StatusTransitionRoleRepository;
import com.taskwise.repo.StatusTransitionRuleRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 状态流转规则配置(需求 20.3、20.4、20.5、20.8、20.16、19.8)。
 * <ul>
 *   <li>(PROJECT_ID, STATUS_OBJECT_TYPE, FROM, TO) 唯一,禁止自环,起终点须属于同一项目与对象类型(20.3、20.4)。</li>
 *   <li>整体保存({@link #saveConfiguration})时,每个非初始启用状态至少有一条入边,
 *       否则拒绝并列出缺少入边的状态名(20.5);逐条删除流转时同样保护被删边的终点。</li>
 *   <li>角色限制(20.8):无记录表示不限制角色。流转条件类型为系统预置,不支持自定义脚本。</li>
 *   <li>仅 PROJECT_CONFIG 可配置(19.8)。</li>
 * </ul>
 */
@Service
public class StatusTransitionService {

    public static final Set<String> RULE_TYPES = Set.of("REQUIRE_FIELD", "REQUIRE_RESPONSIBLE",
            "REQUIRE_ACCOUNTABLE", "REQUIRE_CHILDREN_DONE", "REQUIRE_NO_OPEN_BUG");
    public static final int NAME_MAX = 100;
    public static final int ERROR_MSG_MAX = 500;

    /** 整体保存时的一条流转草稿。 */
    public record TransitionDraft(Long fromStatusId, Long toStatusId, String name) {
    }

    private final StatusTransitionRepository transitions;
    private final StatusTransitionRoleRepository roles;
    private final StatusTransitionRuleRepository rules;
    private final StatusRepository statuses;
    private final ProjectRepository projects;
    private final ProjectRoleRepository projectRoles;
    private final PermissionChecker permissions;

    public StatusTransitionService(StatusTransitionRepository transitions, StatusTransitionRoleRepository roles,
            StatusTransitionRuleRepository rules, StatusRepository statuses, ProjectRepository projects,
            ProjectRoleRepository projectRoles, PermissionChecker permissions) {
        this.transitions = transitions;
        this.roles = roles;
        this.rules = rules;
        this.statuses = statuses;
        this.projects = projects;
        this.projectRoles = projectRoles;
        this.permissions = permissions;
    }

    // ---------------------------------------------------------------- 流转

    /** 新增一条流转,校验唯一、自环、起终点归属(不做入边检查,入边由整体保存校验)。 */
    @Transactional
    public StatusTransition create(Operator operator, Long projectId, String objectType, Long fromStatusId,
            Long toStatusId, String name) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(objectType);
        validateName(name);
        Map<Long, Status> byId = statusesById(projectId, objectType);
        validateEdge(byId, fromStatusId, toStatusId);
        if (transitions.findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(projectId, objectType,
                fromStatusId, toStatusId).isPresent()) {
            throw duplicate(byId, fromStatusId, toStatusId);
        }
        return saveTransition(new StatusTransition(projectId, objectType, fromStatusId, toStatusId, name),
                byId, fromStatusId, toStatusId);
    }

    /** 删除流转及其角色限制、条件;若终点为非初始启用状态且将失去最后一条入边则拒绝。 */
    @Transactional
    public void delete(Operator operator, Long transitionId) {
        StatusTransition t = get(transitionId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        Map<Long, Status> byId = statusesById(t.getProjectId(), t.getStatusObjectType());
        List<StatusTransition> existing = transitions
                .findByProjectIdAndStatusObjectTypeOrderByStatusTransitionIdAsc(t.getProjectId(),
                        t.getStatusObjectType());
        List<StatusTransition> remaining = new ArrayList<>(existing);
        remaining.removeIf(x -> transitionId.equals(x.getStatusTransitionId()));
        Status target = byId.get(t.getToStatusId());
        if (target != null && target.isStatusEnabledFlag() && !target.isStatusInitialFlag()
                && remaining.stream().noneMatch(x -> t.getToStatusId().equals(x.getToStatusId()))) {
            throw missingInbound(List.of(target));
        }
        removeChildren(t.getStatusTransitionId());
        t.markDeleted();
        transitions.saveAndFlush(t);
    }

    /**
     * 以给定列表整体替换某项目某对象类型的流转集合。已存在的 (FROM, TO) 保留(含其角色与条件),
     * 多余的删除,新增的创建。任一校验失败则整体拒绝,已保存配置不变(20.4)。
     */
    @Transactional
    public List<StatusTransition> saveConfiguration(Operator operator, Long projectId, String objectType,
            List<TransitionDraft> drafts) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(objectType);
        List<TransitionDraft> list = drafts == null ? List.of() : drafts;
        Map<Long, Status> byId = statusesById(projectId, objectType);
        Set<String> seen = new HashSet<>();
        for (TransitionDraft d : list) {
            validateName(d.name());
            validateEdge(byId, d.fromStatusId(), d.toStatusId());
            if (!seen.add(d.fromStatusId() + ">" + d.toStatusId())) {
                throw duplicate(byId, d.fromStatusId(), d.toStatusId());
            }
        }
        List<Status> noInbound = new ArrayList<>();
        for (Status s : byId.values()) {
            if (s.isStatusEnabledFlag() && !s.isStatusInitialFlag()
                    && list.stream().noneMatch(d -> s.getStatusId().equals(d.toStatusId()))) {
                noInbound.add(s);
            }
        }
        if (!noInbound.isEmpty()) {
            throw missingInbound(noInbound);
        }

        List<StatusTransition> existing = transitions
                .findByProjectIdAndStatusObjectTypeOrderByStatusTransitionIdAsc(projectId, objectType);
        Map<String, StatusTransition> existingByKey = new HashMap<>();
        for (StatusTransition t : existing) {
            existingByKey.put(t.getFromStatusId() + ">" + t.getToStatusId(), t);
        }
        for (StatusTransition t : existing) {
            if (!seen.contains(t.getFromStatusId() + ">" + t.getToStatusId())) {
                removeChildren(t.getStatusTransitionId());
                t.markDeleted();
                transitions.saveAndFlush(t);
            }
        }
        List<StatusTransition> result = new ArrayList<>();
        for (TransitionDraft d : list) {
            StatusTransition kept = existingByKey.get(d.fromStatusId() + ">" + d.toStatusId());
            if (kept != null) {
                if (!Objects.equals(kept.getStatusTransitionName(), d.name())) {
                    kept.setStatusTransitionName(d.name());
                    kept = saveTransition(kept, byId, d.fromStatusId(), d.toStatusId());
                }
                result.add(kept);
            } else {
                result.add(saveTransition(new StatusTransition(projectId, objectType, d.fromStatusId(),
                        d.toStatusId(), d.name()), byId, d.fromStatusId(), d.toStatusId()));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<StatusTransition> list(Operator operator, Long projectId, String objectType) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(objectType);
        return transitions.findByProjectIdAndStatusObjectTypeOrderByStatusTransitionIdAsc(projectId, objectType);
    }

    @Transactional(readOnly = true)
    public StatusTransition get(Long transitionId) {
        return transitions.findById(transitionId)
                .orElseThrow(() -> new ReferentialIntegrityException("流转不存在", "statusTransitionId"));
    }

    // ---------------------------------------------------------------- 角色限制

    /** 整体设置流转允许的项目角色;空集合表示不限制角色。角色须属于项目所在组织。 */
    @Transactional
    public List<StatusTransitionRole> setRoles(Operator operator, Long transitionId, Set<Long> roleIds) {
        StatusTransition t = get(transitionId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        Set<Long> wanted = roleIds == null ? Set.of() : new LinkedHashSet<>(roleIds);
        Project project = projects.findById(t.getProjectId())
                .orElseThrow(() -> new ReferentialIntegrityException("项目不存在", "projectId"));
        for (Long roleId : wanted) {
            ProjectRole role = roleId == null ? null : projectRoles.findById(roleId).orElse(null);
            if (role == null || !Objects.equals(role.getOrgId(), project.getOrgId())) {
                throw new ValidationFailedException("角色不存在或不属于该项目所在组织: " + roleId, "roleIds");
            }
        }
        List<StatusTransitionRole> current = roles.findByStatusTransitionId(transitionId);
        List<StatusTransitionRole> result = new ArrayList<>();
        Set<Long> have = new HashSet<>();
        for (StatusTransitionRole r : current) {
            if (wanted.contains(r.getRoleId())) {
                have.add(r.getRoleId());
                result.add(r);
            } else {
                r.markDeleted();
                roles.saveAndFlush(r);
            }
        }
        for (Long roleId : wanted) {
            if (!have.contains(roleId)) {
                result.add(roles.saveAndFlush(new StatusTransitionRole(transitionId, roleId)));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<StatusTransitionRole> listRoles(Operator operator, Long transitionId) {
        StatusTransition t = get(transitionId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        return roles.findByStatusTransitionId(transitionId);
    }

    // ---------------------------------------------------------------- 流转条件

    @Transactional
    public StatusTransitionRule addRule(Operator operator, Long transitionId, String ruleType, JsonNode param,
            String errorMsg, boolean enabled) {
        StatusTransition t = get(transitionId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        validateRule(ruleType, param, errorMsg);
        return rules.saveAndFlush(new StatusTransitionRule(transitionId, ruleType, param, errorMsg, enabled));
    }

    @Transactional
    public StatusTransitionRule updateRule(Operator operator, Long ruleId, String ruleType, JsonNode param,
            String errorMsg, boolean enabled, Long rowVersion) {
        StatusTransitionRule r = getRule(ruleId);
        StatusTransition t = get(r.getStatusTransitionId());
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        if (rowVersion == null || !rowVersion.equals(r.getRowVersion())) {
            throw new OptimisticLockConflictException(OptimisticLockTranslator.MESSAGE);
        }
        validateRule(ruleType, param, errorMsg);
        r.setRuleType(ruleType);
        r.setRuleParam(param);
        r.setErrorMsg(errorMsg);
        r.setEnabledFlag(enabled);
        try {
            return rules.saveAndFlush(r);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    @Transactional
    public void deleteRule(Operator operator, Long ruleId) {
        StatusTransitionRule r = getRule(ruleId);
        StatusTransition t = get(r.getStatusTransitionId());
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        r.markDeleted();
        rules.saveAndFlush(r);
    }

    @Transactional(readOnly = true)
    public List<StatusTransitionRule> listRules(Operator operator, Long transitionId) {
        StatusTransition t = get(transitionId);
        permissions.requireProjectPermission(operator, t.getProjectId(), PermissionCode.PROJECT_CONFIG);
        return rules.findByStatusTransitionId(transitionId);
    }

    @Transactional(readOnly = true)
    public StatusTransitionRule getRule(Long ruleId) {
        return rules.findById(ruleId)
                .orElseThrow(() -> new ReferentialIntegrityException("流转条件不存在", "statusTransitionRuleId"));
    }

    // ---------------------------------------------------------------- 内部校验

    private Map<Long, Status> statusesById(Long projectId, String objectType) {
        Map<Long, Status> map = new java.util.LinkedHashMap<>();
        for (Status s : statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(projectId,
                objectType)) {
            map.put(s.getStatusId(), s);
        }
        return map;
    }

    private static void validateEdge(Map<Long, Status> byId, Long from, Long to) {
        if (from == null || !byId.containsKey(from)) {
            throw new ValidationFailedException("起点状态不存在或不属于该项目和对象类型: " + from, "fromStatusId");
        }
        if (to == null || !byId.containsKey(to)) {
            throw new ValidationFailedException("终点状态不存在或不属于该项目和对象类型: " + to, "toStatusId");
        }
        if (from.equals(to)) {
            throw new ValidationFailedException("流转的起点与终点不能相同: " + byId.get(from).getStatusName(),
                    "toStatusId");
        }
    }

    private static DuplicateKeyException duplicate(Map<Long, Status> byId, Long from, Long to) {
        return new DuplicateKeyException("流转已存在: " + byId.get(from).getStatusName() + " → "
                + byId.get(to).getStatusName(), "fromStatusId,toStatusId", from + ">" + to);
    }

    private static ValidationFailedException missingInbound(List<Status> missing) {
        List<String> names = new ArrayList<>();
        for (Status s : missing) {
            names.add(s.getStatusName());
        }
        ValidationFailedException e = new ValidationFailedException(
                "以下非初始启用状态缺少入边流转: " + String.join("、", names), "toStatusId");
        e.with("statusNames", names);
        return e;
    }

    private StatusTransition saveTransition(StatusTransition t, Map<Long, Status> byId, Long from, Long to) {
        try {
            return transitions.saveAndFlush(t);
        } catch (DataIntegrityViolationException e) {
            throw duplicate(byId, from, to);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    private void removeChildren(Long transitionId) {
        for (StatusTransitionRole r : roles.findByStatusTransitionId(transitionId)) {
            r.markDeleted();
            roles.saveAndFlush(r);
        }
        for (StatusTransitionRule r : rules.findByStatusTransitionId(transitionId)) {
            r.markDeleted();
            rules.saveAndFlush(r);
        }
    }

    private static void requireCustomizable(String objectType) {
        if (objectType == null || !StatusService.CUSTOMIZABLE_TYPES.contains(objectType)) {
            throw new ValidationFailedException("对象类型 " + objectType + " 的状态为固定枚举,不可配置流转",
                    "statusObjectType");
        }
    }

    private static void validateName(String name) {
        if (name != null && name.length() > NAME_MAX) {
            throw new ValidationFailedException("STATUS_TRANSITION_NAME 超过 " + NAME_MAX + " 个字符",
                    "statusTransitionName");
        }
    }

    private static void validateRule(String ruleType, JsonNode param, String errorMsg) {
        if (ruleType == null || !RULE_TYPES.contains(ruleType)) {
            throw new ValidationFailedException("流转条件类型非法: " + ruleType, "ruleType");
        }
        if (errorMsg != null && errorMsg.length() > ERROR_MSG_MAX) {
            throw new ValidationFailedException("流转条件错误提示超过 " + ERROR_MSG_MAX + " 个字符", "errorMsg");
        }
        if ("REQUIRE_FIELD".equals(ruleType)) {
            JsonNode field = param == null ? null : param.get("field");
            if (field == null || !field.isTextual() || field.asText().isBlank()) {
                throw new ValidationFailedException("REQUIRE_FIELD 条件的参数必须包含非空的 field 字段名", "ruleParam");
            }
        }
    }
}
