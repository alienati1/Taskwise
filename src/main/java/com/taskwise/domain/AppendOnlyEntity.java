package com.taskwise.domain;

import com.taskwise.common.exception.AppendOnlyViolationException;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Transient;
import java.time.LocalDateTime;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 只追加表基类:仅保留 CREATED_BY 与 CREATED_TIME,不含 UPDATED_*、ROW_VERSION、DELETED_FLAG(需求 1.6)。
 *
 * <p>修改/删除保护(需求 1.6、1.8、11.7)分三层:
 * <ol>
 *   <li>具体实体(STATUS_LOG、STORY_CHANGE_LOG、TEST_CASE_RUN)必须声明 {@code @org.hibernate.annotations.Immutable},
 *       使 Hibernate 不生成 UPDATE 语句。</li>
 *   <li>本类的 {@link #rejectUpdate()}、{@link #rejectRemove()} 回调:任何经 JPA 触发的更新/删除都抛出
 *       {@link AppendOnlyViolationException}。</li>
 *   <li>仓库层:{@code AppendOnlyRepository} 不暴露任何删除方法,其 {@code save} 由
 *       {@code AppendOnlyGuardAspect} 拒绝已持久化的实体。</li>
 * </ol>
 * ARCHIVE_JOB_LOG 的唯一例外见 {@link ArchiveJobLog}。
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class AppendOnlyEntity {

    @CreatedBy
    @Column(name = "CREATED_BY", nullable = false, updatable = false)
    private Long createdBy;

    @CreatedDate
    @Column(name = "CREATED_TIME", nullable = false, updatable = false)
    private LocalDateTime createdTime;

    /** 实体是否已存在于存储中(由加载或持久化回调置位),供仓库层区分"追加"与"修改"。 */
    @Transient
    private boolean persisted;

    @PostLoad
    @PostPersist
    void markPersisted() {
        this.persisted = true;
    }

    public boolean isPersisted() {
        return persisted;
    }

    @PreUpdate
    void rejectUpdate() {
        throw new AppendOnlyViolationException(
                "只追加表不允许修改: " + getClass().getSimpleName());
    }

    @PreRemove
    void rejectRemove() {
        throw new AppendOnlyViolationException(
                "只追加表不允许删除: " + getClass().getSimpleName());
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedTime() {
        return createdTime;
    }
}
