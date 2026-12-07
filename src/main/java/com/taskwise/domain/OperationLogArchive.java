package com.taskwise.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.common.json.OperationDetailConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

/**
 * OPERATION_LOG_ARCHIVE 操作日志归档表,列与 {@link OperationLog} 相同。
 * 主键沿用热表日志 ID(不自动生成),同一条日志无法重复归档(需求 23.5)。
 * 只读映射:行只由归档任务经原生 SQL 批量写入(需求 23.4),永久保留(需求 23.8)。
 */
@Entity
@Immutable
@Table(name = "OPERATION_LOG_ARCHIVE")
public class OperationLogArchive {

    @Id
    @Column(name = "OPERATION_LOG_ID", updatable = false, nullable = false)
    private Long id;

    @Column(name = "ORG_ID", updatable = false)
    private Long orgId;

    @Column(name = "PROJECT_ID", updatable = false)
    private Long projectId;

    @Column(name = "USER_ID", updatable = false)
    private Long userId;

    @Column(name = "OPERATION_PAGE", length = 100, updatable = false)
    private String page;

    @Column(name = "OPERATION_ACTION", length = 200, updatable = false)
    private String action;

    @Enumerated(EnumType.STRING)
    @Column(name = "OPERATION_TYPE", nullable = false, length = 20, updatable = false)
    private OperationType type;

    @Column(name = "OPERATION_OBJECT_TYPE", length = 50, updatable = false)
    private String objectType;

    @Column(name = "OPERATION_OBJECT_ID", updatable = false)
    private Long objectId;

    @Convert(converter = OperationDetailConverter.class)
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "OPERATION_DETAIL", columnDefinition = "jsonb", updatable = false)
    private JsonNode detail;

    @Enumerated(EnumType.STRING)
    @Column(name = "OPERATION_RESULT", nullable = false, length = 20, updatable = false)
    private OperationResult result;

    @Column(name = "OPERATION_ERROR_MSG", length = 1000, updatable = false)
    private String errorMsg;

    @Column(name = "OPERATION_TIME", nullable = false, updatable = false)
    private LocalDateTime operationTime;

    @Column(name = "OPERATION_DURATION_MS", updatable = false)
    private Long durationMs;

    @Column(name = "OPERATION_IP", length = 64, updatable = false)
    private String ip;

    @Column(name = "OPERATION_USER_AGENT", length = 500, updatable = false)
    private String userAgent;

    @Column(name = "OPERATION_TRACE_ID", length = 64, updatable = false)
    private String traceId;

    protected OperationLogArchive() {
    }

    public Long getId() {
        return id;
    }

    public Long getOrgId() {
        return orgId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getPage() {
        return page;
    }

    public String getAction() {
        return action;
    }

    public OperationType getType() {
        return type;
    }

    public String getObjectType() {
        return objectType;
    }

    public Long getObjectId() {
        return objectId;
    }

    public JsonNode getDetail() {
        return detail;
    }

    public OperationResult getResult() {
        return result;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public LocalDateTime getOperationTime() {
        return operationTime;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getIp() {
        return ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getTraceId() {
        return traceId;
    }
}
