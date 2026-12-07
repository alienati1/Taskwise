package com.taskwise.service.config;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.BaseEntity;
import com.taskwise.domain.Status;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 项目状态配置(需求 16.5、16.6、19.1-19.8)。
 * 仅 TICKET、REQUIREMENT、STORY、BUG 可自定义状态;其余对象保持固定枚举。
 * 每次修改后,每个对象类型必须恰有 1 个初始状态且至少 1 个启用的 DONE 类别状态,否则拒绝且不保存。
 */
@Service
public class StatusService {

    public static final Set<String> CUSTOMIZABLE_TYPES = Set.of("TICKET", "REQUIREMENT", "STORY", "BUG");
    public static final Set<String> CATEGORIES = Set.of("NOT_STARTED", "IN_PROGRESS", "DONE");
    public static final int CODE_MAX = 50;
    public static final int NAME_MAX = 100;

    /** 停用结果:未确认且存在使用对象时 applied=false,仅返回受影响数量。 */
    public record DisableOutcome(boolean applied, long affectedCount, Status status) {
    }

    private record Snap(Long id, boolean initial, boolean enabled, String category) {
        static Snap of(Status s) {
            return new Snap(s.getStatusId(), s.isStatusInitialFlag(), s.isStatusEnabledFlag(),
                    s.getStatusCategory());
        }
    }

    private final StatusRepository statuses;
    private final StatusUsageLookup usage;
    private final PermissionChecker permissions;

    public StatusService(StatusRepository statuses, StatusUsageLookup usage, PermissionChecker permissions) {
        this.statuses = statuses;
        this.usage = usage;
        this.permissions = permissions;
    }

    @Transactional
    public Status create(Operator operator, Long projectId, String objectType, String code, String name,
            String category, boolean initial, int sortNo) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(objectType);
        validateCode(code);
        validateName(name);
        validateCategory(category);
        if (statuses.findByProjectIdAndStatusObjectTypeAndStatusCode(projectId, objectType, code).isPresent()) {
            throw new DuplicateKeyException("同一项目同一对象类型内 STATUS_CODE 重复: " + code, "statusCode", code);
        }
        List<Snap> after = snapshots(projectId, objectType);
        after.add(new Snap(null, initial, true, category));
        verifyInvariants(objectType, after);
        return save(new Status(projectId, objectType, code, name, category, initial, sortNo), code);
    }

    /** 修改名称、类别、排序;STATUS_CODE 不可修改。 */
    @Transactional
    public Status update(Operator operator, Long statusId, String name, String category, int sortNo,
            Long rowVersion) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(s, rowVersion);
        validateName(name);
        validateCategory(category);
        List<Snap> after = replace(snapshots(s.getProjectId(), s.getStatusObjectType()),
                new Snap(s.getStatusId(), s.isStatusInitialFlag(), s.isStatusEnabledFlag(), category));
        verifyInvariants(s.getStatusObjectType(), after);
        s.setStatusName(name);
        s.setStatusCategory(category);
        s.setStatusSortNo(sortNo);
        return save(s, s.getStatusCode());
    }

    /** 将指定启用状态设为所属对象类型的唯一初始状态,同时取消原初始状态。 */
    @Transactional
    public Status setInitial(Operator operator, Long statusId, Long rowVersion) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(s, rowVersion);
        if (!s.isStatusEnabledFlag()) {
            throw new ValidationFailedException("停用的状态不能作为初始状态,对象类型 " + s.getStatusObjectType(),
                    "statusInitialFlag");
        }
        List<Status> all = statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(
                s.getProjectId(), s.getStatusObjectType());
        for (Status other : all) {
            if (!other.getStatusId().equals(statusId) && other.isStatusInitialFlag()) {
                other.setStatusInitialFlag(false);
                save(other, other.getStatusCode());
            }
        }
        s.setStatusInitialFlag(true);
        return save(s, s.getStatusCode());
    }

    /** 停用前查询受影响对象数量。 */
    @Transactional(readOnly = true)
    public long previewDisable(Operator operator, Long statusId) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        return usage.countUsage(statusId);
    }

    /**
     * 停用状态。初始状态禁止停用;存在使用对象且 confirmed=false 时不执行,返回受影响数量等待确认。
     */
    @Transactional
    public DisableOutcome disable(Operator operator, Long statusId, Long rowVersion, boolean confirmed) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(s, rowVersion);
        if (s.isStatusInitialFlag()) {
            throw new ValidationFailedException("初始状态不可停用,对象类型 " + s.getStatusObjectType(),
                    "statusEnabledFlag");
        }
        if (!s.isStatusEnabledFlag()) {
            return new DisableOutcome(true, 0, s);
        }
        List<Snap> after = replace(snapshots(s.getProjectId(), s.getStatusObjectType()),
                new Snap(s.getStatusId(), s.isStatusInitialFlag(), false, s.getStatusCategory()));
        verifyInvariants(s.getStatusObjectType(), after);
        long affected = usage.countUsage(statusId);
        if (affected > 0 && !confirmed) {
            return new DisableOutcome(false, affected, s);
        }
        s.setStatusEnabledFlag(false);
        return new DisableOutcome(true, affected, save(s, s.getStatusCode()));
    }

    @Transactional
    public Status enable(Operator operator, Long statusId, Long rowVersion) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireVersion(s, rowVersion);
        s.setStatusEnabledFlag(true);
        return save(s, s.getStatusCode());
    }

    /** 已被对象使用的状态只能停用;删除后仍须满足初始状态与 DONE 状态规则。 */
    @Transactional
    public void delete(Operator operator, Long statusId) {
        Status s = get(statusId);
        permissions.requireProjectPermission(operator, s.getProjectId(), PermissionCode.PROJECT_CONFIG);
        long used = usage.countUsage(statusId);
        if (used > 0) {
            throw new ReferentialIntegrityException("状态已被 " + used + " 个对象使用,仅允许停用", "statusId")
                    .with("affectedCount", used);
        }
        List<Snap> after = snapshots(s.getProjectId(), s.getStatusObjectType());
        after.removeIf(x -> statusId.equals(x.id()));
        verifyInvariants(s.getStatusObjectType(), after);
        s.markDeleted();
        save(s, s.getStatusCode());
    }

    @Transactional(readOnly = true)
    public Status get(Long statusId) {
        return statuses.findById(statusId)
                .orElseThrow(() -> new ReferentialIntegrityException("状态不存在", "statusId"));
    }

    @Transactional(readOnly = true)
    public List<Status> list(Operator operator, Long projectId, String objectType) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(objectType);
        return statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(projectId, objectType);
    }

    private List<Snap> snapshots(Long projectId, String objectType) {
        List<Snap> list = new ArrayList<>();
        for (Status s : statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(projectId,
                objectType)) {
            list.add(Snap.of(s));
        }
        return list;
    }

    private static List<Snap> replace(List<Snap> list, Snap changed) {
        list.replaceAll(x -> changed.id().equals(x.id()) ? changed : x);
        return list;
    }

    private static void verifyInvariants(String objectType, List<Snap> after) {
        long initials = after.stream().filter(Snap::initial).count();
        if (initials != 1) {
            throw new ValidationFailedException("对象类型 " + objectType + " 必须有且只有一个初始状态", "statusInitialFlag")
                    .with("objectType", objectType);
        }
        boolean hasDone = after.stream().anyMatch(x -> x.enabled() && "DONE".equals(x.category()));
        if (!hasDone) {
            throw new ValidationFailedException("对象类型 " + objectType + " 至少需要一个启用的 DONE 类别状态",
                    "statusCategory").with("objectType", objectType);
        }
    }

    private static void requireCustomizable(String objectType) {
        if (objectType == null || !CUSTOMIZABLE_TYPES.contains(objectType)) {
            throw new ValidationFailedException("对象类型 " + objectType + " 的状态为固定枚举,不可自定义",
                    "statusObjectType");
        }
    }

    private static void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ValidationFailedException("STATUS_CODE 不能为空", "statusCode");
        }
        if (code.length() > CODE_MAX) {
            throw new ValidationFailedException("STATUS_CODE 超过 " + CODE_MAX + " 个字符", "statusCode");
        }
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("STATUS_NAME 不能为空", "statusName");
        }
        if (name.length() > NAME_MAX) {
            throw new ValidationFailedException("STATUS_NAME 超过 " + NAME_MAX + " 个字符", "statusName");
        }
    }

    private static void validateCategory(String category) {
        if (category == null || !CATEGORIES.contains(category)) {
            throw new ValidationFailedException("STATUS_CATEGORY 取值非法: " + category, "statusCategory");
        }
    }

    private static void requireVersion(BaseEntity stored, Long submitted) {
        if (submitted == null || !submitted.equals(stored.getRowVersion())) {
            throw new OptimisticLockConflictException(OptimisticLockTranslator.MESSAGE);
        }
    }

    private Status save(Status s, String code) {
        try {
            return statuses.saveAndFlush(s);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("同一项目同一对象类型内 STATUS_CODE 重复: " + code, "statusCode", code);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }
}
