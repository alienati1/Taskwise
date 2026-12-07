package com.taskwise.repo;

import com.taskwise.common.exception.AppendOnlyViolationException;
import com.taskwise.domain.ArchiveJobLog;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * ARCHIVE_JOB_LOG 仓库。唯一允许的更新是 {@link #finish}:把 RUNNING 记录一次性置为 SUCCESS/FAIL
 * 并回写结束时间、迁移条数、错误信息(需求 23.7);已结束的记录不可再改。
 */
public interface ArchiveJobLogRepository extends AppendOnlyRepository<ArchiveJobLog, Long> {

    /** 同组织互斥判断:是否已有指定状态(RUNNING)的任务(需求 23.6)。 */
    boolean existsByOrgIdAndStatus(Long orgId, ArchiveJobLog.Status status);

    /** 仅供 {@link #finish} 使用;条件限定为 RUNNING,故已结束记录不会被改动。 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Transactional
    @Query("update ArchiveJobLog j set j.status = :status, j.endTime = :endTime, "
            + "j.movedCount = :movedCount, j.errorMsg = :errorMsg "
            + "where j.id = :id and j.status = :running")
    int applyFinish(@Param("id") Long id,
                    @Param("status") ArchiveJobLog.Status status,
                    @Param("endTime") LocalDateTime endTime,
                    @Param("movedCount") long movedCount,
                    @Param("errorMsg") String errorMsg,
                    @Param("running") ArchiveJobLog.Status running);

    /**
     * 结束一个归档任务。
     *
     * @throws AppendOnlyViolationException 目标状态不是 SUCCESS/FAIL、迁移条数为负,或记录不存在/已结束
     */
    default void finish(Long id, ArchiveJobLog.Status finalStatus, LocalDateTime endTime,
                        long movedCount, String errorMsg) {
        if (finalStatus != ArchiveJobLog.Status.SUCCESS && finalStatus != ArchiveJobLog.Status.FAIL) {
            throw new AppendOnlyViolationException("归档任务只能结束为 SUCCESS 或 FAIL");
        }
        if (movedCount < 0) {
            throw new AppendOnlyViolationException("迁移条数不能为负");
        }
        int updated = applyFinish(id, finalStatus, endTime, movedCount, errorMsg,
                ArchiveJobLog.Status.RUNNING);
        if (updated != 1) {
            throw new AppendOnlyViolationException("归档任务记录不存在或已结束,不可再修改: " + id);
        }
    }
}
