package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 项目(最小映射,任务 8.1 扩展)。 */
@Entity
@Table(name = "PROJECT")
@SQLRestriction("DELETED_FLAG = false")
public class Project extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PROJECT_ID")
    private Long projectId;

    @Column(name = "PROJECT_NAME", nullable = false)
    private String projectName;

    @Column(name = "ORG_ID", nullable = false)
    private Long orgId;

    protected Project() {
    }

    public Project(String projectName, Long orgId) {
        this.projectName = projectName;
        this.orgId = orgId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getProjectName() {
        return projectName;
    }

    public Long getOrgId() {
        return orgId;
    }
}
