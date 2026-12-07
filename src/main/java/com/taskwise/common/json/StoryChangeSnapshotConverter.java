package com.taskwise.common.json;

import jakarta.persistence.Converter;

@Converter
public class StoryChangeSnapshotConverter extends AbstractJsonAttributeConverter {
    public StoryChangeSnapshotConverter() {
        super("STORY_CHANGE_SNAPSHOT");
    }
}
