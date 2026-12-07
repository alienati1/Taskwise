package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 规则场景(NOTIFY_RULE_EVENT 表)。目标状态码空字符串表示任意状态,仅 STATUS_CHANGE 可填。 */
@Entity
@Table(name = "NOTIFY_RULE_EVENT")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRuleEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RULE_EVENT_ID")
    private Long notifyRuleEventId;

    @Column(name = "NOTIFY_RULE_ID", nullable = false, updatable = false)
    private Long notifyRuleId;

    @Column(name = "NOTIFY_EVENT_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyEventType;

    @Column(name = "NOTIFY_EVENT_TO_STATUS", nullable = false, updatable = false, length = 50)
    private String notifyEventToStatus;

    protected NotifyRuleEvent() {
    }

    public NotifyRuleEvent(Long notifyRuleId, String notifyEventType, String notifyEventToStatus) {
        this.notifyRuleId = notifyRuleId;
        this.notifyEventType = notifyEventType;
        this.notifyEventToStatus = notifyEventToStatus == null ? "" : notifyEventToStatus;
    }

    public Long getNotifyRuleEventId() {
        return notifyRuleEventId;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public String getNotifyEventType() {
        return notifyEventType;
    }

    public String getNotifyEventToStatus() {
        return notifyEventToStatus;
    }
}
