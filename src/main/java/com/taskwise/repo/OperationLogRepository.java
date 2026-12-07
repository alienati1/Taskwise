package com.taskwise.repo;

import com.taskwise.domain.OperationLog;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * OPERATION_LOG 仓库:只暴露追加与读取,不提供 delete(归档任务的批量迁移由任务 14.4 另行提供)。
 */
public interface OperationLogRepository extends Repository<OperationLog, Long> {

    <S extends OperationLog> S save(S entity);

    Optional<OperationLog> findById(Long id);

    List<OperationLog> findAll();

    long count();
}
