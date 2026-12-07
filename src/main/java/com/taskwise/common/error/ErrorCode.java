package com.taskwise.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    CONCURRENT_CONFLICT(HttpStatus.CONFLICT),
    APPEND_ONLY_VIOLATION(HttpStatus.CONFLICT),
    PERMISSION_DENIED(HttpStatus.FORBIDDEN),
    AUTHENTICATION_FAILED(HttpStatus.UNAUTHORIZED),
    DUPLICATE_KEY(HttpStatus.CONFLICT),
    INVALID_TRANSITION(HttpStatus.CONFLICT),
    TRANSITION_RULE_VIOLATION(HttpStatus.CONFLICT),
    REFERENCE_NOT_FOUND(HttpStatus.BAD_REQUEST),
    INVALID_JSON(HttpStatus.BAD_REQUEST),
    ATTACHMENT_INVALID(HttpStatus.BAD_REQUEST),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
