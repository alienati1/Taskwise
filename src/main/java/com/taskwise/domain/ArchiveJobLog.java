package com.taskwise.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * ARCHIVE_JOB_LOG。除"运行结束时回写状态、结束时间、迁移条数、错误信息"外完全只追加(需求 23.7)。
 *
 * <p>该例外是唯一的:所有列在实体层均为 {@code updatable = false},实体没有任何 setter,
 * 因此经实体的更新、删除仍被拒绝;结束回写只能通过
 * {@code ArchiveJobLogRepository#finish},它执行一条仅匹配 RUNNING 记录的定向 UPDATE。
 */
@Entity
@Table(name = "ARCHIVE_JOB_LOG")
public class ArchiveJobLog extends AppendOnlyEntity {

    public enum Status { RUNNING, SUCCESS, FAIL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ARCHIVE_JOB_LOG_ID", updatable = false)
    private Long id;

    @Column(name = "ORG_ID", nullable = false, updatable = false)
    private Long orgId;

    @Column(name = "ARCHIVE_JOB_START_TIME", nullable = false, updatable = false)
    private LocalDateTime startTime;

    @Column(name = "ARCHIVE_JOB_END_TIME", updatable = false)
    private LocalDateTime endTime;

    @Column(name = "ARCHIVE_JOB_MOVED_COUNT", nullable = false, updatable = false)
    private long movedCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "ARCHIVE_JOB_STATUS", nullable = false, length = 20, updatable = false)
    private Status status;

    @Column(name = "ARCHIVE_JOB_ERROR_MSG", length = 2000, updatable = false)
    private String errorMsg;

    protected ArchiveJobLog() {
    }

    private ArchiveJobLog(Long orgId, LocalDateTime startTime) {
        this.orgId = orgId;
        this.startTime = startTime;
        this.status = Status.RUNNING;
        this.movedCount = 0;
    }

    /** 创建一条 RUNNING 状态的新任务记录。 */
    public static ArchiveJobLog start(Long orgId, LocalDateTime startTime) {
        return new ArchiveJobLog(orgId, startTime);
    }

    public Long getId() {
        return id;
    }

    public Long getOrgId() {
        return orgId;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }

    public LocalDateTime getEndTime() {
        return endTime;
    }

    public long getMovedCount() {
        return movedCount;
    }

    public Status getStatus() {
        return status;
    }

    public String getErrorMsg() {
        return errorMsg;
    }
}
