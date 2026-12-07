package com.taskwise.service.config;

import java.time.Instant;

/**
 * 系统参数修改事件(需求 27.2)。Operation_Logger(任务 14.1)监听该事件,
 * 写入类型为 CONFIG 的 Operation_Log:操作人、参数名、修改前后的值、修改时间。
 */
public record SystemParameterChangedEvent(
        long operatorId,
        String parameterName,
        Object oldValue,
        Object newValue,
        Instant changedAt) {

    /** Operation_Log 类型。 */
    public static final String OPERATION_TYPE = "CONFIG";
}
