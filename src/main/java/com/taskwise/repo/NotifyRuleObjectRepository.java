package com.taskwise.repo;

import com.taskwise.domain.NotifyRuleObject;
import java.util.List;

public interface NotifyRuleObjectRepository extends BaseRepository<NotifyRuleObject, Long> {
    List<NotifyRuleObject> findByNotifyRuleId(Long notifyRuleId);
}
