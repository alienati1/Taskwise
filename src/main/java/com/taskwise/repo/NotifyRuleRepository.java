package com.taskwise.repo;

import com.taskwise.domain.NotifyRule;
import java.util.List;
import java.util.Optional;

public interface NotifyRuleRepository extends BaseRepository<NotifyRule, Long> {
    Optional<NotifyRule> findByProjectIdAndNotifyRuleName(Long projectId, String notifyRuleName);

    List<NotifyRule> findByProjectIdOrderByNotifyRuleIdAsc(Long projectId);

    List<NotifyRule> findByNotifyRuleIdIn(java.util.Collection<Long> ids);
}
