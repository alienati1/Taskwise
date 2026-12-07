package com.taskwise.repo;

import com.taskwise.domain.Note;
import java.util.List;

public interface NoteRepository extends BaseRepository<Note, Long> {

    List<Note> findByRelatedObjectTypeAndRelatedObjectId(String relatedObjectType, Long relatedObjectId);
}
