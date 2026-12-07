package com.taskwise.engine.notify;

import java.util.Collection;

/** Pure rule-matching logic (requirement 26.1, 26.2). */
public final class NotifyRuleMatcher {

    /** A rule scene: event type plus optional target status ("" or null = any status). */
    public record EventSpec(String eventType, String toStatus) {
    }

    private NotifyRuleMatcher() {
    }

    /**
     * Whether an enabled rule with the given objects and scenes matches the event. The target-status
     * restriction only applies to STATUS_CHANGE scenes.
     */
    public static boolean matches(NotifyDomainEvent event, Collection<String> ruleObjects,
            Collection<EventSpec> ruleEvents) {
        if (event == null || event.objectType() == null || !ruleObjects.contains(event.objectType())) {
            return false;
        }
        for (EventSpec spec : ruleEvents) {
            if (spec.eventType() == null || !spec.eventType().equals(event.eventType())) {
                continue;
            }
            if (!NotifyDomainEvent.STATUS_CHANGE.equals(event.eventType())) {
                return true;
            }
            String to = spec.toStatus();
            if (to == null || to.isEmpty() || to.equals(event.toStatus())) {
                return true;
            }
        }
        return false;
    }
}
