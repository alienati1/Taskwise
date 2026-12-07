package com.taskwise.engine.notify;

import com.taskwise.domain.NotifyRecord;

/**
 * Pure retry state machine for outbound delivery (requirement 26.7, 26.8).
 *
 * <p>A record starts as PENDING with retryCount 0. A successful attempt moves it to SENT. A failed
 * attempt counts as a retry while retryCount is below the maximum (the record stays PENDING with
 * retryCount + 1); otherwise it becomes FAILED and keeps the failure reason. So a record gets at
 * most {@code 1 + maxRetry} attempts. SENT, READ and FAILED are terminal.
 */
public final class NotifyRetryStateMachine {

    public static final int MAX_ERROR_LENGTH = 2000;

    public record State(String status, int retryCount, String errorMsg) {
        public static State initial() {
            return new State(NotifyRecord.STATUS_PENDING, 0, null);
        }

        public boolean pending() {
            return NotifyRecord.STATUS_PENDING.equals(status);
        }
    }

    private NotifyRetryStateMachine() {
    }

    public static State onSuccess(State current) {
        if (!current.pending()) {
            return current;
        }
        return new State(NotifyRecord.STATUS_SENT, current.retryCount(), null);
    }

    public static State onFailure(State current, int maxRetry, String reason) {
        if (!current.pending()) {
            return current;
        }
        String msg = truncate(reason);
        if (current.retryCount() < maxRetry) {
            return new State(NotifyRecord.STATUS_PENDING, current.retryCount() + 1, msg);
        }
        return new State(NotifyRecord.STATUS_FAILED, current.retryCount(), msg);
    }

    static String truncate(String reason) {
        String r = reason == null || reason.isBlank() ? "unknown error" : reason;
        return r.length() <= MAX_ERROR_LENGTH ? r : r.substring(0, MAX_ERROR_LENGTH);
    }
}
