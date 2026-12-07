package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/**
 * 规则渠道(NOTIFY_RULE_CHANNEL 表)。{@code notifyWebhookSecret} 保存的是 AES-GCM 加密后的密文(Base64),
 * 明文不落库。
 */
@Entity
@Table(name = "NOTIFY_RULE_CHANNEL")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyRuleChannel extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_RULE_CHANNEL_ID")
    private Long notifyRuleChannelId;

    @Column(name = "NOTIFY_RULE_ID", nullable = false, updatable = false)
    private Long notifyRuleId;

    @Column(name = "NOTIFY_CHANNEL_TYPE", nullable = false, updatable = false, length = 20)
    private String notifyChannelType;

    @Column(name = "NOTIFY_TEMPLATE_ID", nullable = false)
    private Long notifyTemplateId;

    @Column(name = "NOTIFY_WEBHOOK_URL", length = 2048)
    private String notifyWebhookUrl;

    @Column(name = "NOTIFY_WEBHOOK_SECRET", length = 4000)
    private String notifyWebhookSecret;

    protected NotifyRuleChannel() {
    }

    public NotifyRuleChannel(Long notifyRuleId, String notifyChannelType, Long notifyTemplateId,
            String notifyWebhookUrl, String encryptedSecret) {
        this.notifyRuleId = notifyRuleId;
        this.notifyChannelType = notifyChannelType;
        this.notifyTemplateId = notifyTemplateId;
        this.notifyWebhookUrl = notifyWebhookUrl;
        this.notifyWebhookSecret = encryptedSecret;
    }

    public Long getNotifyRuleChannelId() {
        return notifyRuleChannelId;
    }

    public Long getNotifyRuleId() {
        return notifyRuleId;
    }

    public String getNotifyChannelType() {
        return notifyChannelType;
    }

    public Long getNotifyTemplateId() {
        return notifyTemplateId;
    }

    public String getNotifyWebhookUrl() {
        return notifyWebhookUrl;
    }

    /** 密文,仅供服务内部使用(如发送时解密),不得进入任何响应。 */
    public String getNotifyWebhookSecret() {
        return notifyWebhookSecret;
    }
}
