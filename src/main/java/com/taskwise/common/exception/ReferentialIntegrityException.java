package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class ReferentialIntegrityException extends DomainException {
    public ReferentialIntegrityException(String message, String field) {
        super(ErrorCode.REFERENCE_NOT_FOUND, message);
        with("field", field);
    }
}
