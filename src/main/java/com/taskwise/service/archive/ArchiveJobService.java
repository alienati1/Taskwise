package com.taskwise.service.archive;

import com.taskwise.domain.ArchiveJobLog;
import com.taskwise.domain.ArchivePolicy;
import com.taskwise.repo.ArchiveJobLogRepository;
import com.taskwise.repo.ArchivePolicyRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Archive_Job(需求 23.3-23.7)。本类自身不开事务:RUNNING 记录先独立提交,
 * 每批迁移由 {@link ArchiveBatchMover} 各自的事务完成,失败只回滚当前批。
 * 已成功的批次保留,下次运行从剩余未归档日志继续(幂等)。
 */
@Service
public class ArchiveJobService {

    private static final Logger log = LoggerFactory.getLogger(ArchiveJobService.class);
    private static final int ERROR_MSG_MAX = 2000;

    public enum Outcome { SUCCESS, FAIL, SKIPPED_RUNNING, SKIPPED_DISABLED }

    public record Result(Outcome outcome, Long jobLogId, long movedCount) {
    }

    private final ArchiveJobLogRepository jobLogs;
    private final ArchivePolicyRepository policies;
    private final ArchiveBatchMover mover;
    private final Clock clock;

    public ArchiveJobService(ArchiveJobLogRepository jobLogs, ArchivePolicyRepository policies,
            ArchiveBatchMover mover, Clock clock) {
        this.jobLogs = jobLogs;
        this.policies = policies;
        this.mover = mover;
        this.clock = clock;
    }

    /** 为一个组织执行一次归档;同组织已有 RUNNING 任务时不启动(需求 23.6)。 */
    public Result run(Long orgId) {
        ArchivePolicy policy = policies.findByOrgId(orgId).orElse(null);
        if (policy != null && !policy.isEnabled()) {
            return new Result(Outcome.SKIPPED_DISABLED, null, 0);
        }
        int hotDays = policy != null ? policy.getHotDays() : ArchivePolicy.DEFAULT_HOT_DAYS;

        if (jobLogs.existsByOrgIdAndStatus(orgId, ArchiveJobLog.Status.RUNNING)) {
            return new Result(Outcome.SKIPPED_RUNNING, null, 0);
        }
        ArchiveJobLog job;
        try {
            job = jobLogs.save(ArchiveJobLog.start(orgId, LocalDateTime.now(clock)));
        } catch (DataIntegrityViolationException e) {
            // 并发启动:部分唯一索引 UK_ARCHIVE_JOB_LOG_ORG_RUNNING 兜底拒绝
            return new Result(Outcome.SKIPPED_RUNNING, null, 0);
        }

        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(hotDays);
        long moved = 0;
        try {
            int batch;
            do {
                batch = mover.moveBatch(orgId, cutoff);
                moved += batch;
            } while (batch > 0);
        } catch (RuntimeException e) {
            log.error("Archive job failed for org {} after moving {} rows", orgId, moved, e);
            jobLogs.finish(job.getId(), ArchiveJobLog.Status.FAIL, LocalDateTime.now(clock), moved,
                    errorMessage(e));
            return new Result(Outcome.FAIL, job.getId(), moved);
        }
        jobLogs.finish(job.getId(), ArchiveJobLog.Status.SUCCESS, LocalDateTime.now(clock), moved, null);
        return new Result(Outcome.SUCCESS, job.getId(), moved);
    }

    private static String errorMessage(Throwable t) {
        String msg = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
        return msg.length() <= ERROR_MSG_MAX ? msg : msg.substring(0, ERROR_MSG_MAX);
    }
}
