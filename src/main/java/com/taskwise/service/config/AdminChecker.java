package com.taskwise.service.config;

/** 最小化的 Admin 判定抽象,由权限层(任务 3.1)提供实现 Bean。 */
public interface AdminChecker {
    boolean isAdmin(long userId);
}
