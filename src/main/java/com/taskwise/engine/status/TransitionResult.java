package com.taskwise.engine.status;

import com.taskwise.domain.DomainObjectType;
import java.time.LocalDateTime;

/** 流转成功后的对象状态与关闭字段(closeTime/closeReason 为最终写入值,可空)。 */
public record TransitionResult(DomainObjectType objectType, long objectId,
        long fromStatusId, long toStatusId, String fromCode, String toCode,
        LocalDateTime closeTime, String closeReason) {
}
