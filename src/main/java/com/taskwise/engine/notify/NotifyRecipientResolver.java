package com.taskwise.engine.notify;

import com.taskwise.domain.Raci;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Pure recipient resolution and de-duplication (requirement 26.3, 26.4, 26.5, 26.11). */
public final class NotifyRecipientResolver {

    private NotifyRecipientResolver() {
    }

    /**
     * Collects candidate user ids: RACI users whose role is in {@code roles}, plus the requester when
     * {@code requesterFlag} is set. The result is de-duplicated and keeps first-seen order. Disabled
     * users are not filtered here; see {@link #retainEnabled}.
     */
    public static Set<Long> candidates(Collection<Raci> raciRows, Collection<String> roles,
            boolean requesterFlag, Long requesterId) {
        Set<Long> result = new LinkedHashSet<>();
        if (raciRows != null) {
            for (Raci r : raciRows) {
                if (r.getUserId() != null && roles.contains(r.getRole())) {
                    result.add(r.getUserId());
                }
            }
        }
        if (requesterFlag && requesterId != null) {
            result.add(requesterId);
        }
        return result;
    }

    /** Keeps only users that are enabled (USER_ENABLED_FLAG = true). */
    public static Set<Long> retainEnabled(Set<Long> candidates, Set<Long> enabledUserIds) {
        Set<Long> result = new LinkedHashSet<>();
        for (Long id : candidates) {
            if (enabledUserIds.contains(id)) {
                result.add(id);
            }
        }
        return result;
    }
}
