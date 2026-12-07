package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 流转允许的项目角色(STATUS_TRANSITION_ROLE 表)。某流转没有任何记录表示不限制角色。 */
@Entity
@Table(name = "STATUS_TRANSITION_ROLE")
@SQLRestriction("DELETED_FLAG = false")
public class StatusTransitionRole extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "STATUS_TRANSITION_ROLE_ID")
    private Long statusTransitionRoleId;

    @Column(name = "STATUS_TRANSITION_ID", nullable = false, updatable = false)
    private Long statusTransitionId;

    @Column(name = "ROLE_ID", nullable = false, updatable = false)
    private Long roleId;

    protected StatusTransitionRole() {
    }

    public StatusTransitionRole(Long statusTransitionId, Long roleId) {
        this.statusTransitionId = statusTransitionId;
        this.roleId = roleId;
    }

    public Long getStatusTransitionRoleId() {
        return statusTransitionRoleId;
    }

    public Long getStatusTransitionId() {
        return statusTransitionId;
    }

    public Long getRoleId() {
        return roleId;
    }
}
