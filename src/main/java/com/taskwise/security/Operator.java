package com.taskwise.security;

import java.security.Principal;

/**
 * 当前操作人。作为认证主体放入安全上下文;{@link #getName()} 返回数字用户 ID 字符串,
 * 供 JpaAuditingConfig 解析为 CREATED_BY/UPDATED_BY。
 */
public record Operator(long userId) implements Principal {
    @Override
    public String getName() {
        return Long.toString(userId);
    }
}
