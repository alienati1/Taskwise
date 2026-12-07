package com.taskwise.repo;

import com.taskwise.domain.BaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * 普通表仓库基类。查询默认由实体上的 @SQLRestriction 过滤已删除记录;
 * 删除一律使用 {@link #softDelete},不要调用物理删除方法(需求 1.4)。
 */
@NoRepositoryBean
public interface BaseRepository<T extends BaseEntity, ID> extends JpaRepository<T, ID> {

    default T softDelete(T entity) {
        entity.markDeleted();
        return save(entity);
    }
}
