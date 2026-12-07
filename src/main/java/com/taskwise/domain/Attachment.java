package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 附件(多态,普通附件与内嵌图片共用)。ATTACHMENT_OBJECT_ID 为空表示尚未绑定对象。 */
@Entity
@Table(name = "ATTACHMENT")
@SQLRestriction("DELETED_FLAG = false")
public class Attachment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ATTACHMENT_ID")
    private Long id;

    @Column(name = "ATTACHMENT_OBJECT_TYPE", nullable = false, length = 20)
    private String objectType;

    @Column(name = "ATTACHMENT_OBJECT_ID")
    private Long objectId;

    @Column(name = "ATTACHMENT_USAGE", nullable = false, length = 20)
    private String usage;

    @Column(name = "ATTACHMENT_FILE_NAME", nullable = false, length = 255)
    private String fileName;

    @Column(name = "ATTACHMENT_FILE_SIZE", nullable = false)
    private Long fileSize;

    @Column(name = "ATTACHMENT_MIME_TYPE", nullable = false, length = 100)
    private String mimeType;

    @Column(name = "ATTACHMENT_STORAGE_KEY", nullable = false, length = 500)
    private String storageKey;

    @Column(name = "ATTACHMENT_HASH", nullable = false, length = 128)
    private String hash;

    @Column(name = "ATTACHMENT_CONFIG_ID", nullable = false)
    private Long configId;

    @Column(name = "PROJECT_ID", nullable = false)
    private Long projectId;

    protected Attachment() {
    }

    public Attachment(String objectType, Long objectId, String usage, String fileName, Long fileSize,
                      String mimeType, String storageKey, String hash, Long configId, Long projectId) {
        this.objectType = objectType;
        this.objectId = objectId;
        this.usage = usage;
        this.fileName = fileName;
        this.fileSize = fileSize;
        this.mimeType = mimeType;
        this.storageKey = storageKey;
        this.hash = hash;
        this.configId = configId;
        this.projectId = projectId;
    }

    public Long getId() {
        return id;
    }

    public String getObjectType() {
        return objectType;
    }

    public Long getObjectId() {
        return objectId;
    }

    public String getUsage() {
        return usage;
    }

    public String getFileName() {
        return fileName;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public String getMimeType() {
        return mimeType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getHash() {
        return hash;
    }

    public Long getConfigId() {
        return configId;
    }

    public Long getProjectId() {
        return projectId;
    }
}
