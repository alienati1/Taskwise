package com.taskwise.repo;

import com.taskwise.domain.NotifyRuleRole;
import java.util.List;

public interface NotifyRuleRoleRepository extends BaseRepository<NotifyRuleRole, Long> {
    List<NotifyRuleRole> findByNotifyRuleId(Long notifyRuleId);
}
