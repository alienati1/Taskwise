package com.taskwise.engine.log;

/**
 * 日志写入失败的告警钩子(需求 22.4)。实现不得抛出异常;默认实现 {@link LoggingOperationLogFailureAlert}
 * 立即输出 ERROR 日志并累加失败计数,可替换为指标或通知系统实现。
 */
public interface OperationLogFailureAlert {

    void onWriteFailure(OperationLogEntry entry, Throwable cause);
}
