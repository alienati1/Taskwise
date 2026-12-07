package com.taskwise.engine.status;

import com.taskwise.domain.DomainObjectType;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Status_Engine 访问业务对象(工单、需求、故事、缺陷)的适配接口。
 * 引擎只依赖本接口,不依赖具体业务实体。
 */
public interface StatusSubjectAccess {

    /** 对象当前状态与关闭字段。 */
    record SubjectState(long projectId, long statusId, LocalDateTime closeTime, String closeReason) {
    }

    /** 加载未删除的对象;不存在返回 empty。 */
    Optional<SubjectState> load(DomainObjectType type, long objectId);

    /** 该类型的关闭原因列名,如 BUG_CLOSE_REASON。 */
    String closeReasonColumn(DomainObjectType type);

    /**
     * 读取对象的某个字段值。字段必须在该类型的白名单内,否则抛出 ValidationFailedException。
     * 对象或值不存在返回 null。
     */
    Object fieldValue(DomainObjectType type, long objectId, String field);

    /**
     * 写入新状态与关闭字段(closeTime、closeReason 即最终值,可为 null)。
     * 仅当对象当前状态仍为 expectedStatusId 时更新,否则抛出异常。
     */
    void updateStatus(DomainObjectType type, long objectId, long expectedStatusId, long toStatusId,
            LocalDateTime closeTime, String closeReason, long operatorId, LocalDateTime now);

    /** 需求下非 DONE 类别的故事数,或故事下非 DONE/CANCELLED 的任务数;其他类型返回 0。 */
    long countUnfinishedChildren(DomainObjectType type, long objectId);

    /** STORY_ID 指向该故事且不处于 DONE 类别的缺陷数。 */
    long countOpenBugs(long storyId);
}
