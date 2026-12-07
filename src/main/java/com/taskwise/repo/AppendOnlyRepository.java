package com.taskwise.repo;

import com.taskwise.domain.AppendOnlyEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.Repository;

/**
 * 只追加表仓库基类(STATUS_LOG、STORY_CHANGE_LOG、TEST_CASE_RUN、ARCHIVE_JOB_LOG)。
 * 只暴露追加与查询;不提供任何 delete 方法。{@link #save} 只接受新实体,
 * 传入已持久化实体会被 {@code AppendOnlyGuardAspect} 以 AppendOnlyViolationException 拒绝(需求 1.6、1.8)。
 */
@NoRepositoryBean
public interface AppendOnlyRepository<T extends AppendOnlyEntity, ID> extends Repository<T, ID> {

    /** 追加一条新记录。 */
    <S extends T> S save(S entity);

    Optional<T> findById(ID id);

    boolean existsById(ID id);

    List<T> findAll();

    long count();
}
