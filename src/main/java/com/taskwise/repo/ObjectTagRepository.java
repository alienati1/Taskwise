package com.taskwise.repo;

import com.taskwise.domain.ObjectTag;
import java.util.List;

public interface ObjectTagRepository extends BaseRepository<ObjectTag, Long> {

    List<ObjectTag> findByObjectTypeAndObjectId(String objectType, Long objectId);
}
