package com.taskwise.service.archive;

import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.ArchivePolicy;
import com.taskwise.engine.log.OperationLogRecorder;
import com.taskwise.repo.ArchivePolicyRepository;
import com.taskwise.repo.OrgRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 归档策略(需求 23.1、23.2):每组织一条,默认 ARCHIVE_HOT_DAYS = 90,范围 1~3650,仅 Admin 可改。
 * 被拒绝的修改(无权限或取值越界)不写库,原值保持不变。策略变更以 CONFIG 类型写入操作日志。
 */
@Service
public class ArchivePolicyService {

    static final String PAGE = "归档策略";
    static final String OBJECT_TYPE = "ARCHIVE_POLICY";

    /** 策略视图;尚未保存过的组织返回默认值,{@code id} 与 {@code rowVersion} 为 null。 */
    public record PolicyView(Long id, Long orgId, int hotDays, boolean enabled, Long rowVersion) {
    }

    private final ArchivePolicyRepository policies;
    private final OrgRepository orgs;
    private final PermissionChecker permissions;
    private final OperationLogRecorder recorder;

    public ArchivePolicyService(ArchivePolicyRepository policies, OrgRepository orgs,
            PermissionChecker permissions, OperationLogRecorder recorder) {
        this.policies = policies;
        this.orgs = orgs;
        this.permissions = permissions;
        this.recorder = recorder;
    }

    @Transactional(readOnly = true)
    public PolicyView get(Long orgId) {
        return policies.findByOrgId(orgId).map(ArchivePolicyService::view)
                .orElseGet(() -> new PolicyView(null, orgId, ArchivePolicy.DEFAULT_HOT_DAYS, true, null));
    }

    /**
     * 修改策略。{@code enabled} 为 null 表示保持原值;{@code rowVersion} 对已存在的策略必填。
     */
    @Transactional
    public PolicyView update(Operator operator, Long orgId, Integer hotDays, Boolean enabled, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        if (hotDays == null || hotDays < ArchivePolicy.MIN_HOT_DAYS || hotDays > ArchivePolicy.MAX_HOT_DAYS) {
            throw new ValidationFailedException("ARCHIVE_HOT_DAYS 取值越界,必须为 "
                    + ArchivePolicy.MIN_HOT_DAYS + " 至 " + ArchivePolicy.MAX_HOT_DAYS + " 的整数", "archiveHotDays");
        }
        if (orgId == null || !orgs.existsById(orgId)) {
            throw new ReferentialIntegrityException("组织不存在", "orgId");
        }
        ArchivePolicy policy = policies.findByOrgId(orgId).orElse(null);
        int beforeDays = ArchivePolicy.DEFAULT_HOT_DAYS;
        boolean beforeEnabled = true;
        if (policy == null) {
            policy = new ArchivePolicy(orgId);
        } else {
            if (rowVersion == null || !rowVersion.equals(policy.getRowVersion())) {
                throw new OptimisticLockConflictException(OptimisticLockTranslator.MESSAGE);
            }
            beforeDays = policy.getHotDays();
            beforeEnabled = policy.isEnabled();
        }
        policy.setHotDays(hotDays);
        if (enabled != null) {
            policy.setEnabled(enabled);
        }
        ArchivePolicy saved = policies.save(policy);

        long userId = operator.userId();
        if (beforeDays != saved.getHotDays()) {
            logChange(userId, orgId, saved.getId(), "ARCHIVE_HOT_DAYS", beforeDays, saved.getHotDays());
        }
        if (beforeEnabled != saved.isEnabled()) {
            logChange(userId, orgId, saved.getId(), "ARCHIVE_ENABLED_FLAG", beforeEnabled, saved.isEnabled());
        }
        return view(saved);
    }

    /** 事务提交后再写日志,避免回滚的修改留下日志;无事务同步时直接写。 */
    private void logChange(long userId, Long orgId, Long policyId, String field, Object before, Object after) {
        Runnable write = () -> recorder.recordConfigChange(userId, orgId, PAGE, "修改归档策略", OBJECT_TYPE,
                policyId, field, before, after);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    write.run();
                }
            });
        } else {
            write.run();
        }
    }

    private static PolicyView view(ArchivePolicy p) {
        return new PolicyView(p.getId(), p.getOrgId(), p.getHotDays(), p.isEnabled(), p.getRowVersion());
    }
}
