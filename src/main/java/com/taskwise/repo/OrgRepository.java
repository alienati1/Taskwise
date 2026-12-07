package com.taskwise.repo;

import com.taskwise.domain.Org;
import java.util.Optional;

public interface OrgRepository extends BaseRepository<Org, Long> {
    /** 精确匹配(区分大小写),仅未删除记录。 */
    Optional<Org> findByOrgName(String orgName);
}
