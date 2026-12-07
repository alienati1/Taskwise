package com.taskwise.security;

import com.taskwise.service.config.AdminChecker;
import org.springframework.stereotype.Component;

/** 基于权限数据源的 Admin 判定(启用且 USER_ADMIN_FLAG 为真)。 */
@Component
public class RepositoryAdminChecker implements AdminChecker {

    private final PermissionDataSource dataSource;

    public RepositoryAdminChecker(PermissionDataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public boolean isAdmin(long userId) {
        return dataSource.isOrgAdmin(userId);
    }
}
