package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * 状态流转记录(STATUS_LOG 表),只追加、永久保留(需求 16)。多态关联,对象无数据库外键。
 * 操作人取 CREATED_BY,操作时间取 CREATED_TIME。
 */
@Entity
@Immutable
@Table(name = "STATUS_LOG")
public class StatusLog extends AppendOnlyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "STATUS_LOG_ID", updatable = false)
    private Long id;

    @Column(name = "STATUS_LOG_OBJECT_TYPE", nullable = false, length = 20, updatable = false)
    private String objectType;

    @Column(name = "STATUS_LOG_OBJECT_ID", nullable = false, updatable = false)
    private Long objectId;

    @Column(name = "STATUS_LOG_FROM_CODE", length = 50, updatable = false)
    private String fromCode;

    @Column(name = "STATUS_LOG_TO_CODE", nullable = false, length = 50, updatable = false)
    private String toCode;

    @Column(name = "STATUS_LOG_REMARK", length = 500, updatable = false)
    private String remark;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    protected StatusLog() {
    }

    public StatusLog(String objectType, Long objectId, String fromCode, String toCode, String remark,
            Long projectId) {
        this.objectType = objectType;
        this.objectId = objectId;
        this.fromCode = fromCode;
        this.toCode = toCode;
        this.remark = remark;
        this.projectId = projectId;
    }

    public Long getId() {
        return id;
    }

    public String getObjectType() {
        return objectType;
    }

    public Long getObjectId() {
        return objectId;
    }

    public String getFromCode() {
        return fromCode;
    }

    public String getToCode() {
        return toCode;
    }

    public String getRemark() {
        return remark;
    }

    public Long getProjectId() {
        return projectId;
    }
}
