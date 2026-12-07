package com.taskwise.security;

import com.taskwise.common.exception.PermissionDeniedException;
import java.util.Objects;

/**
 * 权限校验核心:组织级要求 USER_ADMIN_FLAG,项目级要求项目成员角色持有对应权限点。
 * 不依赖 Spring,可直接用内存 {@link PermissionDataSource} 测试。
 * 两级校验相互独立:组织管理员不因此自动获得项目权限点。
 */
public class PermissionChecker {

    /** 组织级操作所需权限的标识(用于错误提示)。 */
    public static final String ORG_ADMIN = "USER_ADMIN";

    private final PermissionDataSource dataSource;

    public PermissionChecker(PermissionDataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
    }

    public boolean isOrgAdmin(long userId) {
        return dataSource.isOrgAdmin(userId);
    }

    public boolean hasProjectPermission(long userId, long projectId, PermissionCode required) {
        Objects.requireNonNull(required);
        return dataSource.projectPermissions(userId, projectId).contains(required);
    }

    /** 不满足时抛出权限不足,调用方不应已执行任何写操作。 */
    public void requireOrgAdmin(Operator operator) {
        if (operator == null || !isOrgAdmin(operator.userId())) {
            throw new PermissionDeniedException("权限不足:需要组织管理员权限", ORG_ADMIN);
        }
    }

    public void requireProjectPermission(Operator operator, long projectId, PermissionCode required) {
        if (operator == null || !hasProjectPermission(operator.userId(), projectId, required)) {
            throw new PermissionDeniedException("权限不足:需要权限点 " + required.name(), required.name());
        }
    }
}
