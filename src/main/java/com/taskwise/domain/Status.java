package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 项目自定义状态(STATUS 表),适用于 TICKET、REQUIREMENT、STORY、BUG。STATUS_CODE 创建后不可修改。 */
@Entity
@Table(name = "STATUS")
@SQLRestriction("DELETED_FLAG = false")
public class Status extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "STATUS_ID")
    private Long statusId;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    @Column(name = "STATUS_OBJECT_TYPE", nullable = false, updatable = false)
    private String statusObjectType;

    @Column(name = "STATUS_CODE", nullable = false, updatable = false)
    private String statusCode;

    @Column(name = "STATUS_NAME", nullable = false)
    private String statusName;

    @Column(name = "STATUS_CATEGORY", nullable = false)
    private String statusCategory;

    @Column(name = "STATUS_INITIAL_FLAG", nullable = false)
    private boolean statusInitialFlag;

    @Column(name = "STATUS_SORT_NO", nullable = false)
    private int statusSortNo;

    @Column(name = "STATUS_ENABLED_FLAG", nullable = false)
    private boolean statusEnabledFlag = true;

    protected Status() {
    }

    public Status(Long projectId, String statusObjectType, String statusCode, String statusName,
            String statusCategory, boolean statusInitialFlag, int statusSortNo) {
        this.projectId = projectId;
        this.statusObjectType = statusObjectType;
        this.statusCode = statusCode;
        this.statusName = statusName;
        this.statusCategory = statusCategory;
        this.statusInitialFlag = statusInitialFlag;
        this.statusSortNo = statusSortNo;
    }

    public Long getStatusId() {
        return statusId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getStatusObjectType() {
        return statusObjectType;
    }

    public String getStatusCode() {
        return statusCode;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public String getStatusCategory() {
        return statusCategory;
    }

    public void setStatusCategory(String statusCategory) {
        this.statusCategory = statusCategory;
    }

    public boolean isStatusInitialFlag() {
        return statusInitialFlag;
    }

    public void setStatusInitialFlag(boolean statusInitialFlag) {
        this.statusInitialFlag = statusInitialFlag;
    }

    public int getStatusSortNo() {
        return statusSortNo;
    }

    public void setStatusSortNo(int statusSortNo) {
        this.statusSortNo = statusSortNo;
    }

    public boolean isStatusEnabledFlag() {
        return statusEnabledFlag;
    }

    public void setStatusEnabledFlag(boolean statusEnabledFlag) {
        this.statusEnabledFlag = statusEnabledFlag;
    }
}
