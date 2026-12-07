package com.taskwise.repo;

import com.taskwise.domain.Status;
import java.util.List;
import java.util.Optional;

public interface StatusRepository extends BaseRepository<Status, Long> {
    Optional<Status> findByProjectIdAndStatusObjectTypeAndStatusCode(Long projectId, String statusObjectType,
            String statusCode);

    List<Status> findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(Long projectId,
            String statusObjectType);
}
