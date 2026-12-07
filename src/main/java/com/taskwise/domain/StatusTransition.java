package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 状态流转白名单(STATUS_TRANSITION 表):存在记录才允许 FROM → TO 流转。 */
@Entity
@Table(name = "STATUS_TRANSITION")
@SQLRestriction("DELETED_FLAG = false")
public class StatusTransition extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "STATUS_TRANSITION_ID")
    private Long statusTransitionId;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    @Column(name = "STATUS_OBJECT_TYPE", nullable = false, updatable = false)
    private String statusObjectType;

    @Column(name = "FROM_STATUS_ID", nullable = false, updatable = false)
    private Long fromStatusId;

    @Column(name = "TO_STATUS_ID", nullable = false, updatable = false)
    private Long toStatusId;

    @Column(name = "STATUS_TRANSITION_NAME", length = 100)
    private String statusTransitionName;

    protected StatusTransition() {
    }

    public StatusTransition(Long projectId, String statusObjectType, Long fromStatusId, Long toStatusId,
            String statusTransitionName) {
        this.projectId = projectId;
        this.statusObjectType = statusObjectType;
        this.fromStatusId = fromStatusId;
        this.toStatusId = toStatusId;
        this.statusTransitionName = statusTransitionName;
    }

    public Long getStatusTransitionId() {
        return statusTransitionId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getStatusObjectType() {
        return statusObjectType;
    }

    public Long getFromStatusId() {
        return fromStatusId;
    }

    public Long getToStatusId() {
        return toStatusId;
    }

    public String getStatusTransitionName() {
        return statusTransitionName;
    }

    public void setStatusTransitionName(String statusTransitionName) {
        this.statusTransitionName = statusTransitionName;
    }
}
