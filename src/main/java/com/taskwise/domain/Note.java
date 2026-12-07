package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;

/** 备注(多态)。 */
@Entity
@Table(name = "NOTE")
@SQLRestriction("DELETED_FLAG = false")
public class Note extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTE_ID")
    private Long id;

    @Column(name = "NOTE_BODY", nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "NOTE_RELATED_OBJECT_TYPE", nullable = false, length = 32)
    private String relatedObjectType;

    @Column(name = "NOTE_RELATED_OBJECT_ID", nullable = false)
    private Long relatedObjectId;

    @Column(name = "PROJECT_ID", nullable = false)
    private Long projectId;

    protected Note() {
    }

    public Note(String body, String relatedObjectType, Long relatedObjectId, Long projectId) {
        this.body = body;
        this.relatedObjectType = relatedObjectType;
        this.relatedObjectId = relatedObjectId;
        this.projectId = projectId;
    }

    public Long getId() {
        return id;
    }

    public String getBody() {
        return body;
    }

    public String getRelatedObjectType() {
        return relatedObjectType;
    }

    public Long getRelatedObjectId() {
        return relatedObjectId;
    }

    public Long getProjectId() {
        return projectId;
    }
}
