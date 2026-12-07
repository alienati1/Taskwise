package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class DuplicateKeyException extends DomainException {
    public DuplicateKeyException(String message, String field, Object existingValue) {
        super(ErrorCode.DUPLICATE_KEY, message);
        with("field", field);
        with("existingValue", existingValue);
    }
}
