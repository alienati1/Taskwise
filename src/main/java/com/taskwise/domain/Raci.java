package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 责任分配(多态,对象无数据库外键)。 */
@Entity
@Table(name = "RACI")
@SQLRestriction("DELETED_FLAG = false")
public class Raci extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RACI_ID")
    private Long id;

    @Column(name = "RACI_OBJECT_TYPE", nullable = false, length = 32)
    private String objectType;

    @Column(name = "RACI_OBJECT_ID", nullable = false)
    private Long objectId;

    @Column(name = "USER_ID", nullable = false)
    private Long userId;

    @Column(name = "RACI_ROLE", nullable = false, length = 32)
    private String role;

    @Column(name = "PROJECT_ID", nullable = false)
    private Long projectId;

    protected Raci() {
    }

    public Raci(String objectType, Long objectId, Long userId, String role, Long projectId) {
        this.objectType = objectType;
        this.objectId = objectId;
        this.userId = userId;
        this.role = role;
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

    public Long getUserId() {
        return userId;
    }

    public String getRole() {
        return role;
    }

    public Long getProjectId() {
        return projectId;
    }
}
