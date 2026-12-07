package com.taskwise.service.fk;

import java.util.Optional;

/**
 * 被引用记录的查询接口,使 {@link ForeignKeyValidator} 可脱离数据库测试。
 * 生产实现按表名查询未逻辑删除的记录。
 */
public interface ReferenceLookup {

    /**
     * 查询被引用记录。
     *
     * @param table 被引用表名(如 {@code STORY})
     * @param id    被引用记录主键
     * @return 记录不存在返回 empty;存在返回其信息(无项目归属的表 projectId 为 null)
     */
    Optional<ReferenceInfo> find(String table, Long id);

    /** 被引用记录的信息。 */
    record ReferenceInfo(Long projectId) {
    }
}
