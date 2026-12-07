package com.taskwise.repo;

import com.taskwise.domain.ProjectMember;
import java.util.List;
import java.util.Optional;

public interface ProjectMemberRepository extends BaseRepository<ProjectMember, Long> {
    Optional<ProjectMember> findByProjectIdAndUserId(Long projectId, Long userId);

    List<ProjectMember> findByProjectId(Long projectId);

    boolean existsByRoleId(Long roleId);
}
