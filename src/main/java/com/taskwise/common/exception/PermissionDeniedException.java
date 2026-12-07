package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

public class PermissionDeniedException extends DomainException {
    public PermissionDeniedException(String message, String requiredPermission) {
        super(ErrorCode.PERMISSION_DENIED, message);
        with("requiredPermission", requiredPermission);
    }
}
