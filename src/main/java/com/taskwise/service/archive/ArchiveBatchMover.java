package com.taskwise.service.archive;

import com.taskwise.repo.OperationLogArchiveRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 单批迁移(需求 23.4、23.5):同一事务内先写 OPERATION_LOG_ARCHIVE,再删除 OPERATION_LOG 中的同一批日志。
 * 任何异常或删除条数不符都会抛出并回滚整批,该批日志仍留在热表且未写入归档表。
 * 只处理 OPERATION_LOG;STATUS_LOG 永不归档(需求 23.11)。
 */
@Component
public class ArchiveBatchMover {

    public static final int BATCH_SIZE = 1000;

    private final OperationLogArchiveRepository repository;

    public ArchiveBatchMover(OperationLogArchiveRepository repository) {
        this.repository = repository;
    }

    /**
     * 迁移一批(最多 {@link #BATCH_SIZE} 条)。
     *
     * @return 本批迁移条数;0 表示没有剩余待归档日志
     */
    @Transactional
    public int moveBatch(Long orgId, LocalDateTime cutoff) {
        List<Long> ids = repository.findIdsToArchive(orgId, cutoff, BATCH_SIZE);
        if (ids.isEmpty()) {
            return 0;
        }
        repository.copyFromHot(ids);
        int deleted = repository.deleteHotByIds(ids);
        if (deleted != ids.size()) {
            throw new IllegalStateException("归档批次删除条数与迁移条数不一致: 期望 " + ids.size() + ", 实际 " + deleted);
        }
        return ids.size();
    }
}
