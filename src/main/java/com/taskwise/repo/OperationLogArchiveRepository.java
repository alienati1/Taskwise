package com.taskwise.repo;

import com.taskwise.domain.OperationLogArchive;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * OPERATION_LOG_ARCHIVE 仓库:读取与归档任务专用的批量迁移原生 SQL。
 * 不提供 save/delete;迁移方法必须在调用方的事务内执行(由 ArchiveBatchMover 保证)。
 */
public interface OperationLogArchiveRepository extends Repository<OperationLogArchive, Long> {

    Optional<OperationLogArchive> findById(Long id);

    long count();

    /** 选出某组织最早的一批待归档热表日志 ID(OPERATION_TIME 早于切分点)。 */
    @Query(value = "SELECT OPERATION_LOG_ID FROM OPERATION_LOG WHERE ORG_ID = :orgId "
            + "AND OPERATION_TIME < :cutoff ORDER BY OPERATION_LOG_ID LIMIT :limit", nativeQuery = true)
    List<Long> findIdsToArchive(@Param("orgId") Long orgId, @Param("cutoff") LocalDateTime cutoff,
            @Param("limit") int limit);

    /** 把指定热表日志复制到归档表;已存在的主键被忽略,保证归档表中同一日志至多一条。 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "INSERT INTO OPERATION_LOG_ARCHIVE (OPERATION_LOG_ID, ORG_ID, PROJECT_ID, USER_ID, "
            + "OPERATION_PAGE, OPERATION_ACTION, OPERATION_TYPE, OPERATION_OBJECT_TYPE, OPERATION_OBJECT_ID, "
            + "OPERATION_DETAIL, OPERATION_RESULT, OPERATION_ERROR_MSG, OPERATION_TIME, OPERATION_DURATION_MS, "
            + "OPERATION_IP, OPERATION_USER_AGENT, OPERATION_TRACE_ID) "
            + "SELECT OPERATION_LOG_ID, ORG_ID, PROJECT_ID, USER_ID, OPERATION_PAGE, OPERATION_ACTION, "
            + "OPERATION_TYPE, OPERATION_OBJECT_TYPE, OPERATION_OBJECT_ID, OPERATION_DETAIL, OPERATION_RESULT, "
            + "OPERATION_ERROR_MSG, OPERATION_TIME, OPERATION_DURATION_MS, OPERATION_IP, OPERATION_USER_AGENT, "
            + "OPERATION_TRACE_ID FROM OPERATION_LOG WHERE OPERATION_LOG_ID IN (:ids) "
            + "ON CONFLICT (OPERATION_LOG_ID) DO NOTHING", nativeQuery = true)
    int copyFromHot(@Param("ids") List<Long> ids);

    /** 删除热表中已写入归档表的日志;返回删除条数。仅归档任务使用。 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM OPERATION_LOG WHERE OPERATION_LOG_ID IN (:ids)", nativeQuery = true)
    int deleteHotByIds(@Param("ids") List<Long> ids);
}
