package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 对象标签(多态)。 */
@Entity
@Table(name = "OBJECT_TAG")
@SQLRestriction("DELETED_FLAG = false")
public class ObjectTag extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "OBJECT_TAG_ID")
    private Long id;

    @Column(name = "TAG_ID", nullable = false)
    private Long tagId;

    @Column(name = "OBJECT_TAG_OBJECT_TYPE", nullable = false, length = 32)
    private String objectType;

    @Column(name = "OBJECT_TAG_OBJECT_ID", nullable = false)
    private Long objectId;

    protected ObjectTag() {
    }

    public ObjectTag(Long tagId, String objectType, Long objectId) {
        this.tagId = tagId;
        this.objectType = objectType;
        this.objectId = objectId;
    }

    public Long getId() {
        return id;
    }

    public Long getTagId() {
        return tagId;
    }

    public String getObjectType() {
        return objectType;
    }

    public Long getObjectId() {
        return objectId;
    }
}
