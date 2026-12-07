package com.taskwise.service.config;

/** 统计使用某状态的对象数量(TICKET / REQUIREMENT / STORY / BUG 中未逻辑删除的行)。 */
public interface StatusUsageLookup {

    long countUsage(Long statusId);
}
