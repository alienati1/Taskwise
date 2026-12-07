package com.taskwise.security;

import java.util.Optional;

/** 项目级 7 个固定权限点,与 ROLE_PERMISSION_CODE 的 CHECK 约束一致。 */
public enum PermissionCode {
    PROJECT_VIEW,
    PROJECT_EDIT,
    PROJECT_DELETE,
    PROJECT_ADMIN,
    PROJECT_CONFIG,
    LOG_VIEW,
    DATA_EXPORT;

    /** 未知码值返回 empty,调用方按"无权限"处理。 */
    public static Optional<PermissionCode> parse(String code) {
        if (code == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(code));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
