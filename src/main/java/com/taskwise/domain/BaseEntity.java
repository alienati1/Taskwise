package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import org.hibernate.annotations.SQLRestriction;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 普通表(非只追加表)基类,承载 Audit_Fields(需求 1.1)。
 *
 * <ul>
 *   <li>ROW_VERSION 映射为 {@link Version},版本不一致时更新被拒绝且记录不变(需求 1.2、1.3)。</li>
 *   <li>DELETED_FLAG 为逻辑删除标记,默认查询通过 {@link SQLRestriction} 过滤已删除记录(需求 1.4)。
 *       若具体实体上发现该限制未生效,请在具体实体类上重复声明同一注解。</li>
 *   <li>CREATED_*、UPDATED_* 由 Spring Data 审计填充:操作人来自 AuditorAware,时间来自注入的 Clock。</li>
 * </ul>
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@SQLRestriction("DELETED_FLAG = false")
public abstract class BaseEntity {

    @CreatedBy
    @Column(name = "CREATED_BY", nullable = false, updatable = false)
    private Long createdBy;

    @CreatedDate
    @Column(name = "CREATED_TIME", nullable = false, updatable = false)
    private LocalDateTime createdTime;

    @LastModifiedBy
    @Column(name = "UPDATED_BY", nullable = false)
    private Long updatedBy;

    @LastModifiedDate
    @Column(name = "UPDATED_TIME", nullable = false)
    private LocalDateTime updatedTime;

    @Version
    @Column(name = "ROW_VERSION", nullable = false)
    private Long rowVersion;

    @Column(name = "DELETED_FLAG", nullable = false)
    private boolean deletedFlag = false;

    /** 逻辑删除:仅置删除标记,其余字段保持不变。 */
    public void markDeleted() {
        this.deletedFlag = true;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedTime() {
        return createdTime;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public LocalDateTime getUpdatedTime() {
        return updatedTime;
    }

    public Long getRowVersion() {
        return rowVersion;
    }

    /** 更新请求携带的 ROW_VERSION;合并游离实体时由 Hibernate 与存储值比对。 */
    public void setRowVersion(Long rowVersion) {
        this.rowVersion = rowVersion;
    }

    public boolean isDeletedFlag() {
        return deletedFlag;
    }
}
