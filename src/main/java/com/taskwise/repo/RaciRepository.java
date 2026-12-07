package com.taskwise.repo;

import com.taskwise.domain.Raci;
import java.util.List;
import java.util.Optional;

public interface RaciRepository extends BaseRepository<Raci, Long> {

    List<Raci> findByObjectTypeAndObjectId(String objectType, Long objectId);

    List<Raci> findByObjectTypeAndObjectIdAndRole(String objectType, Long objectId, String role);

    Optional<Raci> findByObjectTypeAndObjectIdAndUserIdAndRole(String objectType, Long objectId,
            Long userId, String role);
}
