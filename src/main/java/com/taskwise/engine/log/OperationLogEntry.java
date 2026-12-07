package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.domain.OperationResult;
import com.taskwise.domain.OperationType;
import java.time.LocalDateTime;

/**
 * 待写入的一条操作日志。{@code userId}、{@code orgId}、{@code projectId}、{@code objectType}、{@code objectId}
 * 均可为空(未登录事件,需求 22.6);{@code type} 与 {@code result} 必填。
 * {@code detail} 在写入前由 {@link OperationLogRecorder} 再做一次脱敏,调用方无需保证已脱敏。
 */
public record OperationLogEntry(
        Long orgId,
        Long projectId,
        Long userId,
        String page,
        String action,
        OperationType type,
        String objectType,
        Long objectId,
        JsonNode detail,
        OperationResult result,
        String errorMsg,
        LocalDateTime operationTime,
        Long durationMs,
        String ip,
        String userAgent,
        String traceId) {
}
