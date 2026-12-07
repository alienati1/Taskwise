package com.taskwise.repo;

import com.taskwise.domain.NotifyRuleEvent;
import java.util.List;

public interface NotifyRuleEventRepository extends BaseRepository<NotifyRuleEvent, Long> {
    List<NotifyRuleEvent> findByNotifyRuleId(Long notifyRuleId);
}
