package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class InvalidTransitionException extends DomainException {
    public InvalidTransitionException(String message, String fromStatus, String toStatus) {
        super(ErrorCode.INVALID_TRANSITION, message);
        with("fromStatus", fromStatus);
        with("toStatus", toStatus);
    }
}
