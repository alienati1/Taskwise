package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 通知模板(NOTIFY_TEMPLATE 表)。EMAIL/IN_APP 正文为 Markdown,WEBHOOK 正文为 JSON 文本且主题为空。 */
@Entity
@Table(name = "NOTIFY_TEMPLATE")
@SQLRestriction("DELETED_FLAG = false")
public class NotifyTemplate extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFY_TEMPLATE_ID")
    private Long notifyTemplateId;

    @Column(name = "PROJECT_ID", nullable = false, updatable = false)
    private Long projectId;

    @Column(name = "NOTIFY_TEMPLATE_NAME", nullable = false, length = 100)
    private String notifyTemplateName;

    @Column(name = "NOTIFY_CHANNEL_TYPE", nullable = false, length = 20)
    private String notifyChannelType;

    @Column(name = "NOTIFY_TEMPLATE_SUBJECT", length = 500)
    private String notifyTemplateSubject;

    @Column(name = "NOTIFY_TEMPLATE_BODY", nullable = false, columnDefinition = "TEXT")
    private String notifyTemplateBody;

    protected NotifyTemplate() {
    }

    public NotifyTemplate(Long projectId, String name, String channelType, String subject, String body) {
        this.projectId = projectId;
        this.notifyTemplateName = name;
        this.notifyChannelType = channelType;
        this.notifyTemplateSubject = subject;
        this.notifyTemplateBody = body;
    }

    public Long getNotifyTemplateId() {
        return notifyTemplateId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public String getNotifyTemplateName() {
        return notifyTemplateName;
    }

    public void setNotifyTemplateName(String notifyTemplateName) {
        this.notifyTemplateName = notifyTemplateName;
    }

    public String getNotifyChannelType() {
        return notifyChannelType;
    }

    public void setNotifyChannelType(String notifyChannelType) {
        this.notifyChannelType = notifyChannelType;
    }

    public String getNotifyTemplateSubject() {
        return notifyTemplateSubject;
    }

    public void setNotifyTemplateSubject(String notifyTemplateSubject) {
        this.notifyTemplateSubject = notifyTemplateSubject;
    }

    public String getNotifyTemplateBody() {
        return notifyTemplateBody;
    }

    public void setNotifyTemplateBody(String notifyTemplateBody) {
        this.notifyTemplateBody = notifyTemplateBody;
    }
}
