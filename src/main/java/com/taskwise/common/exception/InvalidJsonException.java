package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class InvalidJsonException extends DomainException {
    public enum Reason { EMPTY, SYNTAX, OVERSIZE }

    public InvalidJsonException(String message, String field, Reason reason) {
        super(ErrorCode.INVALID_JSON, message);
        with("field", field);
        with("reason", reason.name());
    }
}
