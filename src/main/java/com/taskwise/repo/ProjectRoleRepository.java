package com.taskwise.repo;

import com.taskwise.domain.ProjectRole;
import java.util.List;
import java.util.Optional;

public interface ProjectRoleRepository extends BaseRepository<ProjectRole, Long> {
    Optional<ProjectRole> findByOrgIdAndRoleName(Long orgId, String roleName);

    List<ProjectRole> findByOrgId(Long orgId);
}
