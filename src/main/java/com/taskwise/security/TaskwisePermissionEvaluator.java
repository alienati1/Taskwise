package com.taskwise.security;

import java.io.Serializable;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;

/**
 * 供 @PreAuthorize 使用:
 * <ul>
 *   <li>{@code hasPermission(null, 'USER_ADMIN')}:组织级,要求 USER_ADMIN_FLAG。</li>
 *   <li>{@code hasPermission(#projectId, 'PROJECT', 'PROJECT_EDIT')}:项目级,要求成员角色持有该权限点。</li>
 * </ul>
 * 其他形式或无法解析的输入一律拒绝。
 */
public class TaskwisePermissionEvaluator implements PermissionEvaluator {
    public static final String PROJECT_TARGET = "PROJECT";

    private final PermissionChecker checker;

    public TaskwisePermissionEvaluator(PermissionChecker checker) {
        this.checker = checker;
    }

    @Override
    public boolean hasPermission(Authentication auth, Object target, Object permission) {
        Operator op = operatorOf(auth);
        if (op == null || target != null || !PermissionChecker.ORG_ADMIN.equals(permission)) {
            return false;
        }
        return checker.isOrgAdmin(op.userId());
    }

    @Override
    public boolean hasPermission(Authentication auth, Serializable targetId, String targetType, Object permission) {
        Operator op = operatorOf(auth);
        if (op == null || !PROJECT_TARGET.equals(targetType) || !(targetId instanceof Number id)
                || !(permission instanceof String code)) {
            return false;
        }
        return PermissionCode.parse(code)
                .map(c -> checker.hasProjectPermission(op.userId(), id.longValue(), c))
                .orElse(false);
    }

    private static Operator operatorOf(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Operator op) {
            return op;
        }
        return null;
    }
}
