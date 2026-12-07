package com.taskwise.repo;

import com.taskwise.domain.Attachment;
import java.util.List;

public interface AttachmentRepository extends BaseRepository<Attachment, Long> {

    List<Attachment> findByObjectTypeAndObjectId(String objectType, Long objectId);
}
