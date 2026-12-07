package com.taskwise.repo;

import com.taskwise.domain.StatusTransition;
import java.util.List;
import java.util.Optional;

public interface StatusTransitionRepository extends BaseRepository<StatusTransition, Long> {
    List<StatusTransition> findByProjectIdAndStatusObjectTypeOrderByStatusTransitionIdAsc(Long projectId,
            String statusObjectType);

    Optional<StatusTransition> findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(Long projectId,
            String statusObjectType, Long fromStatusId, Long toStatusId);

    List<StatusTransition> findByFromStatusId(Long fromStatusId);
}
