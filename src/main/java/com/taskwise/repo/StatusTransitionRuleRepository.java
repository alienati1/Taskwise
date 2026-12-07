package com.taskwise.repo;

import com.taskwise.domain.StatusTransitionRule;
import java.util.List;

public interface StatusTransitionRuleRepository extends BaseRepository<StatusTransitionRule, Long> {
    List<StatusTransitionRule> findByStatusTransitionId(Long statusTransitionId);
}
