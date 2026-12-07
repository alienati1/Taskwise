package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 规则接收责任角色(NOTIFY_RULE_ROLE 表),RACI_ROLE 取 RESPONSIBLE/ACCOUNTABLE/CONSULTED/INFORMED。 */
@Entity
@Table(name = "NOTIFY_RULE_ROLE")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRuleRole extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RULE_ROLE_ID")
    private Long notifyRuleRoleId;

    @Column(name = "NOTIFY_RULE_ID", nullable = false, updatable = false)
    private Long notifyRuleId;

    @Column(name = "RACI_ROLE", nullable = false, updatable = false, length = 20)
    private String raciRole;

    protected NotifyRuleRole() {
    }

    public NotifyRuleRole(Long notifyRuleId, String raciRole) {
        this.notifyRuleId = notifyRuleId;
        this.raciRole = raciRole;
    }

    public Long getNotifyRuleRoleId() {
        return notifyRuleRoleId;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public String getRaciRole() {
        return raciRole;
    }
}
