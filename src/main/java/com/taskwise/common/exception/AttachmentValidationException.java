package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class AttachmentValidationException extends DomainException {
    public AttachmentValidationException(String message, String reason) {
        super(ErrorCode.ATTACHMENT_INVALID, message);
        with("reason", reason);
    }
}
