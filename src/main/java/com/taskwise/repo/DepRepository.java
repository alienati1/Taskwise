package com.taskwise.repo;

import com.taskwise.domain.Dep;
import java.util.List;
import java.util.Optional;

public interface DepRepository extends BaseRepository<Dep, Long> {
    Optional<Dep> findByOrgIdAndDepName(Long orgId, String depName);

    List<Dep> findByOrgId(Long orgId);

    boolean existsByOrgId(Long orgId);
}
