package com.taskwise.repo;

import com.taskwise.domain.ArchivePolicy;
import java.util.Optional;

public interface ArchivePolicyRepository extends BaseRepository<ArchivePolicy, Long> {
    /** 每个组织至多一条(未删除范围内唯一)。 */
    Optional<ArchivePolicy> findByOrgId(Long orgId);
}
