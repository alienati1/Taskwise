package com.taskwise.engine.status;

import java.time.LocalDateTime;

/**
 * 状态流转成功后发布的事件。在流转事务内发布,监听方使用
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)} 即可保证只在提交后收到,回滚时不会收到。
 */
public record StatusChangedEvent(String objectType, long objectId, long projectId,
        String fromCode, String toCode, long operatorId, LocalDateTime time) {
}
