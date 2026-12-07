package com.taskwise.service.archive;

import com.taskwise.domain.Org;
import com.taskwise.repo.OrgRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每日 02:00 触发各组织的归档任务(需求 23.3)。
 *
 * <p>组织表没有时区列,因此使用统一的可配置时区 {@code taskwise.archive.zone}(默认 Asia/Shanghai)
 * 解释 02:00;触发时刻可用 {@code taskwise.archive.cron} 调整。设置
 * {@code taskwise.archive.scheduler-enabled=false} 可关闭定时触发。多实例部署时,
 * 同组织互斥由 ARCHIVE_JOB_LOG 的部分唯一索引兜底。
 */
@Component
@ConditionalOnProperty(name = "taskwise.archive.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class ArchiveJobScheduler {

    private static final Logger log = LoggerFactory.getLogger(ArchiveJobScheduler.class);

    private final OrgRepository orgs;
    private final ArchiveJobService jobs;

    public ArchiveJobScheduler(OrgRepository orgs, ArchiveJobService jobs) {
        this.orgs = orgs;
        this.jobs = jobs;
    }

    @Scheduled(cron = "${taskwise.archive.cron:0 0 2 * * *}", zone = "${taskwise.archive.zone:Asia/Shanghai}")
    public void runDaily() {
        for (Org org : orgs.findAll()) {
            try {
                jobs.run(org.getOrgId());
            } catch (RuntimeException e) {
                log.error("Archive job crashed for org {}", org.getOrgId(), e);
            }
        }
    }
}
