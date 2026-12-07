package com.taskwise.security;

import java.util.Set;

/** 权限判定所需的数据读取接口(与持久化解耦,便于无 Spring 测试)。 */
public interface PermissionDataSource {

    /** 用户存在、未删除且处于启用状态。 */
    boolean isActiveUser(long userId);

    /** 用户处于启用状态且 USER_ADMIN_FLAG 为真。 */
    boolean isOrgAdmin(long userId);

    /** 用户在项目中所属角色包含的权限点;非成员、用户停用或角色不存在时为空集。 */
    Set<PermissionCode> projectPermissions(long userId, long projectId);
}
