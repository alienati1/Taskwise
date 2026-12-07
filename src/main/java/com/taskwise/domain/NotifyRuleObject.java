package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 规则对象(NOTIFY_RULE_OBJECT 表),限于 TICKET、REQUIREMENT、STORY、TASK、BUG。 */
@Entity
@Table(name = "NOTIFY_RULE_OBJECT")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRuleObject extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RULE_OBJECT_ID")
    private Long notifyRuleObjectId;

    @Column(name = "NOTIFY_RULE_ID", nullable = false, updatable = false)
    private Long notifyRuleId;

    @Column(name = "NOTIFY_OBJECT_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyObjectType;

    protected NotifyRuleObject() {
    }

    public NotifyRuleObject(Long notifyRuleId, String notifyObjectType) {
        this.notifyRuleId = notifyRuleId;
        this.notifyObjectType = notifyObjectType;
    }

    public Long getNotifyRuleObjectId() {
        return notifyRuleObjectId;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public String getNotifyObjectType() {
        return notifyObjectType;
    }
}
