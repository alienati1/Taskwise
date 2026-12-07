package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.SQLRestriction;

/**
 * Notification record (NOTIFY_RECORD). Subject and body are rendered snapshots; they are never
 * changed after creation (Property 69). USER_ID is null for WEBHOOK records.
 */
@Entity
@Table(name = "NOTIFY_RECORD")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRecord extends BaseEntity {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_READ = "READ";

    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_IN_APP = "IN_APP";
    public static final String CHANNEL_WEBHOOK = "WEBHOOK";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RECORD_ID")
    private Long notifyRecordId;

    @Column(name = "NOTIFY_RULE_ID", nullable = false, updatable = false)
    private Long notifyRuleId;

    @Column(name = "USER_ID", updatable = false)
    private Long userId;

    @Column(name = "NOTIFY_CHANNEL_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyChannelType;

    @Column(name = "NOTIFY_OBJECT_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyObjectType;

    @Column(name = "NOTIFY_OBJECT_ID", nullable = false, updatable = false)
    private Long notifyObjectId;

    @Column(name = "NOTIFY_EVENT_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyEventType;

    @Column(name = "NOTIFY_RECORD_SUBJECT", updatable = false, length = 500)
    private String notifyRecordSubject;

    @Column(name = "NOTIFY_RECORD_BODY", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String notifyRecordBody;

    @Column(name = "NOTIFY_RECORD_STATUS", nullable = false, length = 20)
    private String notifyRecordStatus = STATUS_PENDING;

    @Column(name = "NOTIFY_RECORD_RETRY_COUNT", nullable = false)
    private int notifyRecordRetryCount;

    @Column(name = "NOTIFY_RECORD_SEND_TIME")
    private LocalDateTime notifyRecordSendTime;

    @Column(name = "NOTIFY_RECORD_READ_TIME")
    private LocalDateTime notifyRecordReadTime;

    @Column(name = "NOTIFY_RECORD_ERROR_MSG", length = 2000)
    private String notifyRecordErrorMsg;

    protected NotifyRecord() {
    }

    public NotifyRecord(Long notifyRuleId, Long userId, String channelType, String objectType, Long objectId,
            String eventType, String subject, String body) {
        this.notifyRuleId = notifyRuleId;
        this.userId = userId;
        this.notifyChannelType = channelType;
        this.notifyObjectType = objectType;
        this.notifyObjectId = objectId;
        this.notifyEventType = eventType;
        this.notifyRecordSubject = subject;
        this.notifyRecordBody = body;
    }

    /** Applies a delivery state computed by {@code NotifyRetryStateMachine}. */
    public void applyDelivery(String status, int retryCount, String errorMsg, LocalDateTime sendTime) {
        this.notifyRecordStatus = status;
        this.notifyRecordRetryCount = retryCount;
        this.notifyRecordErrorMsg = errorMsg;
        if (STATUS_SENT.equals(status)) {
            this.notifyRecordSendTime = sendTime;
        }
    }

    /**
     * Marks an in-app notification as read. Idempotent: if it was already read, the first read time
     * and status are kept and {@code false} is returned.
     */
    public boolean markRead(LocalDateTime now) {
        if (notifyRecordReadTime != null || STATUS_READ.equals(notifyRecordStatus)) {
            return false;
        }
        this.notifyRecordReadTime = now;
        this.notifyRecordStatus = STATUS_READ;
        return true;
    }

    public Long getNotifyRecordId() {
        return notifyRecordId;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public Long getUserId() {
        return userId;
    }

    public String getNotifyChannelType() {
        return notifyChannelType;
    }

    public String getNotifyObjectType() {
        return notifyObjectType;
    }

    public Long getNotifyObjectId() {
        return notifyObjectId;
    }

    public String getNotifyEventType() {
        return notifyEventType;
    }

    public String getNotifyRecordSubject() {
        return notifyRecordSubject;
    }

    public String getNotifyRecordBody() {
        return notifyRecordBody;
    }

    public String getNotifyRecordStatus() {
        return notifyRecordStatus;
    }

    public int getNotifyRecordRetryCount() {
        return notifyRecordRetryCount;
    }

    public LocalDateTime getNotifyRecordSendTime() {
        return notifyRecordSendTime;
    }

    public LocalDateTime getNotifyRecordReadTime() {
        return notifyRecordReadTime;
    }

    public String getNotifyRecordErrorMsg() {
        return notifyRecordErrorMsg;
    }
}
