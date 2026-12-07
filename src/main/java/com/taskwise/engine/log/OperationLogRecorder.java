package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskwise.domain.OperationLog;
import com.taskwise.domain.OperationResult;
import com.taskwise.domain.OperationType;
import com.taskwise.repo.OperationLogRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.Executor;

/**
 * 操作日志写入入口(需求 22.3、22.4)。{@link #record} 只把写入任务提交到专用线程池后立即返回,
 * 调用方的业务线程不等待数据库;任何失败(提交被拒绝、入库异常)都只触发告警,绝不向调用方抛出。
 *
 * <p>调用时机:业务事务已提交之后。Controller 切面在请求处理完成后调用;事件监听器使用
 * {@code AFTER_COMMIT}(无事务时直接执行)。
 */
public class OperationLogRecorder {

    private final OperationLogRepository repository;
    private final Executor executor;
    private final Clock clock;
    private final OperationLogFailureAlert alert;

    public OperationLogRecorder(OperationLogRepository repository, Executor executor, Clock clock,
            OperationLogFailureAlert alert) {
        this.repository = repository;
        this.executor = executor;
        this.clock = clock;
        this.alert = alert;
    }

    /** 异步记录;永不抛出。 */
    public void record(OperationLogEntry entry) {
        try {
            executor.execute(() -> write(entry));
        } catch (Throwable t) {
            fail(entry, t);
        }
    }

    /** 便捷方法:记录一条 CONFIG 类型日志,detail 为字段级 before/after(例如附件配置、归档策略、通知规则变更)。 */
    public void recordConfigChange(Long userId, Long orgId, String page, String action, String objectType,
            Long objectId, String field, Object before, Object after) {
        ArrayNode changes = JsonNodeFactory.instance.arrayNode();
        changes.add(OperationDetailSanitizer.fieldChange(field,
                OperationDetailSanitizer.toNode(before), OperationDetailSanitizer.toNode(after)));
        ObjectNode detail = JsonNodeFactory.instance.objectNode();
        detail.set("changes", changes);
        record(new OperationLogEntry(orgId, null, userId, page, action, OperationType.CONFIG, objectType,
                objectId, detail, OperationResult.SUCCESS, null, LocalDateTime.now(clock), 0L, null, null,
                null));
    }

    /** 同步写入,由线程池调用;对外可见以便测试。 */
    void write(OperationLogEntry entry) {
        try {
            repository.save(toEntity(entry));
        } catch (Throwable t) {
            fail(entry, t);
        }
    }

    OperationLog toEntity(OperationLogEntry e) {
        if (e.type() == null || e.result() == null) {
            throw new IllegalArgumentException("operation type and result are required");
        }
        JsonNode detail = OperationDetailSanitizer.sanitize(e.detail());
        LocalDateTime time = e.operationTime() != null ? e.operationTime() : LocalDateTime.now(clock);
        return new OperationLog(e.orgId(), e.projectId(), e.userId(), cut(e.page(), 100), cut(e.action(), 200),
                e.type(), cut(e.objectType(), 50), e.objectId(), detail, e.result(), cut(e.errorMsg(), 1000),
                time, e.durationMs(), cut(e.ip(), 64), cut(e.userAgent(), 500), cut(e.traceId(), 64));
    }

    private void fail(OperationLogEntry entry, Throwable cause) {
        try {
            alert.onWriteFailure(entry, cause);
        } catch (Throwable ignored) {
            // 告警失败也不得影响业务
        }
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
