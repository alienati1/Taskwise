package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 通知规则(NOTIFY_RULE 表)。对象、场景、角色、渠道在子表中。 */
@Entity
@Table(name = "NOTIFY_RULE")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRule extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RULE_ID")
    private Long notifyRuleId;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    @Column(name = "NOTIFY_RULE_NAME", nullable = false, length = 100)
    private String notifyRuleName;

    @Column(name = "NOTIFY_RULE_REQUESTER_FLAG", nullable = false)
    private boolean notifyRuleRequesterFlag;

    @Column(name = "NOTIFY_RULE_ENABLED_FLAG", nullable = false)
    private boolean notifyRuleEnabledFlag;

    protected NotifyRule() {
    }

    public NotifyRule(Long projectId, String name, boolean requesterFlag, boolean enabled) {
        this.projectId = projectId;
        this.notifyRuleName = name;
        this.notifyRuleRequesterFlag = requesterFlag;
        this.notifyRuleEnabledFlag = enabled;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getNotifyRuleName() {
        return notifyRuleName;
    }

    public void setNotifyRuleName(String notifyRuleName) {
        this.notifyRuleName = notifyRuleName;
    }

    public boolean isNotifyRuleRequesterFlag() {
        return notifyRuleRequesterFlag;
    }

    public void setNotifyRuleRequesterFlag(boolean notifyRuleRequesterFlag) {
        this.notifyRuleRequesterFlag = notifyRuleRequesterFlag;
    }

    public boolean isNotifyRuleEnabledFlag() {
        return notifyRuleEnabledFlag;
    }

    public void setNotifyRuleEnabledFlag(boolean notifyRuleEnabledFlag) {
        this.notifyRuleEnabledFlag = notifyRuleEnabledFlag;
    }
}
