package com.taskwise.repo;

import com.taskwise.domain.NotifyTemplate;
import java.util.List;
import java.util.Optional;

public interface NotifyTemplateRepository extends BaseRepository<NotifyTemplate, Long> {
    Optional<NotifyTemplate> findByProjectIdAndNotifyTemplateName(Long projectId, String notifyTemplateName);

    List<NotifyTemplate> findByProjectIdOrderByNotifyTemplateIdAsc(Long projectId);
}
