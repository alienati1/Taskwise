package com.taskwise.repo;

import com.taskwise.domain.NotifyRuleChannel;
import java.util.List;

public interface NotifyRuleChannelRepository extends BaseRepository<NotifyRuleChannel, Long> {
    List<NotifyRuleChannel> findByNotifyRuleId(Long notifyRuleId);

    List<NotifyRuleChannel> findByNotifyTemplateId(Long notifyTemplateId);
}
