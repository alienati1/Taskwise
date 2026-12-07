package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 角色权限点(最小映射)。 */
@Entity
@Table(name = "ROLE_PERMISSION")
@SQLRestriction("DELETED_FLAG = false")
public class RolePermission extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ROLE_PERMISSION_ID")
    private Long rolePermissionId;

    @Column(name = "ROLE_ID", nullable = false)
    private Long roleId;

    @Column(name = "ROLE_PERMISSION_CODE", nullable = false)
    private String rolePermissionCode;

    protected RolePermission() {
    }

    public RolePermission(Long roleId, String rolePermissionCode) {
        this.roleId = roleId;
        this.rolePermissionCode = rolePermissionCode;
    }

    public Long getRolePermissionId() {
        return rolePermissionId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public String getRolePermissionCode() {
        return rolePermissionCode;
    }
}
