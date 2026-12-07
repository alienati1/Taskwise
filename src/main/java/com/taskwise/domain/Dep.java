package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 部门,归属于组织。 */
@Entity
@Table(name = "DEP")
@SQLRestriction("DELETED_FLAG = false")
public class Dep extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DEP_ID")
    private Long depId;

    @Column(name = "DEP_NAME", nullable = false)
    private String depName;

    @Column(name = "ORG_ID", nullable = false)
    private Long orgId;

    protected Dep() {
    }

    public Dep(String depName, Long orgId) {
        this.depName = depName;
        this.orgId = orgId;
    }

    public Long getDepId() {
        return depId;
    }

    public String getDepName() {
        return depName;
    }

    public void setDepName(String depName) {
        this.depName = depName;
    }

    public Long getOrgId() {
        return orgId;
    }

    public void setOrgId(Long orgId) {
        this.orgId = orgId;
    }
}
