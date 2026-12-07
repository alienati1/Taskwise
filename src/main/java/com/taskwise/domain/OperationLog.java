package com.taskwise.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskwise.common.json.OperationDetailConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

/**
 * OPERATION_LOG 操作日志。只追加:{@link Immutable} 使 Hibernate 不生成 UPDATE,实体没有 setter。
 * 不使用通用审计字段和逻辑删除;仅归档任务(任务 14.4)可批量删除。
 *
 * <p>{@code userId} 为空表示匿名(未登录)事件,见迁移 V4。{@code orgId}、{@code projectId} 无外键。
 */
@Entity
@Immutable
@Table(name = "OPERATION_LOG")
public class OperationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "OPERATION_LOG_ID", updatable = false)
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

    protected OperationLog() {
    }

    @SuppressWarnings("checkstyle:ParameterNumber")
    public OperationLog(Long orgId, Long projectId, Long userId, String page, String action,
            OperationType type, String objectType, Long objectId, JsonNode detail,
            OperationResult result, String errorMsg, LocalDateTime operationTime, Long durationMs,
            String ip, String userAgent, String traceId) {
        this.orgId = orgId;
        this.projectId = projectId;
        this.userId = userId;
        this.page = page;
        this.action = action;
        this.type = type;
        this.objectType = objectType;
        this.objectId = objectId;
        this.detail = detail;
        this.result = result;
        this.errorMsg = errorMsg;
        this.operationTime = operationTime;
        this.durationMs = durationMs;
        this.ip = ip;
        this.userAgent = userAgent;
        this.traceId = traceId;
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
