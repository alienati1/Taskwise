package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 项目角色(最小映射)。 */
@Entity
@Table(name = "PROJECT_ROLE")
@SQLRestriction("DELETED_FLAG = false")
public class ProjectRole extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ROLE_ID")
    private Long roleId;

    @Column(name = "ROLE_NAME", nullable = false)
    private String roleName;

    @Column(name = "ORG_ID", nullable = false)
    private Long orgId;

    protected ProjectRole() {
    }

    public ProjectRole(String roleName, Long orgId) {
        this.roleName = roleName;
        this.orgId = orgId;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public Long getRoleId() {
        return roleId;
    }

    public String getRoleName() {
        return roleName;
    }

    public Long getOrgId() {
        return orgId;
    }
}
