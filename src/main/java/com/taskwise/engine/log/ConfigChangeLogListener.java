package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskwise.domain.OperationResult;
import com.taskwise.domain.OperationType;
import com.taskwise.service.config.SystemParameterChangedEvent;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 系统参数修改事件 → CONFIG 类型 Operation_Log(需求 22.8、27.2)。
 * 事务提交后触发;无事务时(fallbackExecution)立即触发。写入由 {@link OperationLogRecorder} 异步完成。
 */
@Component
public class ConfigChangeLogListener {

    static final String PAGE = "SystemParameter";
    static final String OBJECT_TYPE = "SYSTEM_PARAMETER";

    private final OperationLogRecorder recorder;
    private final ZoneId zone;

    public ConfigChangeLogListener(OperationLogRecorder recorder, java.time.Clock clock) {
        this.recorder = recorder;
        this.zone = clock.getZone();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSystemParameterChanged(SystemParameterChangedEvent event) {
        try {
            recorder.record(toEntry(event));
        } catch (Throwable ignored) {
            // 监听器不得影响发布方的业务
        }
    }

    OperationLogEntry toEntry(SystemParameterChangedEvent event) {
        ArrayNode changes = JsonNodeFactory.instance.arrayNode();
        changes.add(OperationDetailSanitizer.fieldChange(event.parameterName(),
                OperationDetailSanitizer.toNode(event.oldValue()),
                OperationDetailSanitizer.toNode(event.newValue())));
        ObjectNode detail = JsonNodeFactory.instance.objectNode();
        detail.set("changes", changes);
        return new OperationLogEntry(null, null, event.operatorId(), PAGE,
                "UPDATE_SYSTEM_PARAMETER " + event.parameterName(), OperationType.CONFIG, OBJECT_TYPE, null,
                detail, OperationResult.SUCCESS, null,
                LocalDateTime.ofInstant(event.changedAt(), zone), 0L, null, null, MDC.get("traceId"));
    }
}
