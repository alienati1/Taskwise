package com.taskwise.service.raci;

import com.taskwise.domain.DomainObjectType;
import java.util.List;
import java.util.Optional;

/**
 * RACI 所需的对象信息查询。对象实体由后续任务提供,此处只依赖该接口,
 * 默认实现 {@link JdbcRaciObjectLookup} 直接查询业务表。
 */
public interface RaciObjectLookup {

    /** 对象所属项目 ID;对象不存在或已逻辑删除时返回 empty。 */
    Optional<Long> projectIdOf(DomainObjectType type, Long objectId);

    /**
     * 项目内用户作为 RESPONSIBLE 或 ACCOUNTABLE 且对象尚未完成的记录。
     * TICKET/REQUIREMENT/STORY/BUG 按 STATUS_CATEGORY 非 DONE 判断,TASK 按状态非 DONE/CANCELLED 判断。
     */
    List<UnfinishedAssignment> findUnfinishedAssignments(Long projectId, Long userId);

    record UnfinishedAssignment(String objectType, Long objectId, String role) {
    }
}
