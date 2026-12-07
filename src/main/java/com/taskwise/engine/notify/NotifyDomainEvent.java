package com.taskwise.engine.notify;

/**
 * Domain event consumed by the Notification_Engine. Business services publish exactly one event per
 * business action (via ApplicationEventPublisher) inside the business transaction; the engine reacts
 * after commit.
 *
 * @param eventType    CREATE, STATUS_CHANGE, NOTE or CHANGE
 * @param objectType   TICKET, REQUIREMENT, STORY, TASK or BUG
 * @param objectId     id of the business object
 * @param projectId    owning project (selects the notification rules)
 * @param fromStatus   previous status code (STATUS_CHANGE only, otherwise null)
 * @param toStatus     target status code (STATUS_CHANGE only, otherwise null)
 * @param operatorId   user who performed the action
 * @param noteBody     note text (NOTE only)
 * @param storyVersion story version label (CHANGE of a story only)
 * @param title        object title, for the OBJECT_TITLE placeholder
 * @param requesterId  TICKET_REQUESTER_ID, only for TICKET objects (null otherwise)
 */
public record NotifyDomainEvent(String eventType, String objectType, Long objectId, Long projectId,
        String fromStatus, String toStatus, Long operatorId, String noteBody, String storyVersion,
        String title, Long requesterId) {

    public static final String CREATE = "CREATE";
    public static final String STATUS_CHANGE = "STATUS_CHANGE";
    public static final String NOTE = "NOTE";
    public static final String CHANGE = "CHANGE";
}
