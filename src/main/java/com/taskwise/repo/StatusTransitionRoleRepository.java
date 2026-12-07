package com.taskwise.repo;

import com.taskwise.domain.StatusTransitionRole;
import java.util.List;

public interface StatusTransitionRoleRepository extends BaseRepository<StatusTransitionRole, Long> {
    List<StatusTransitionRole> findByStatusTransitionId(Long statusTransitionId);
}
