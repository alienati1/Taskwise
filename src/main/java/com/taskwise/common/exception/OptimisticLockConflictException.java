package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

/** 需求 1.3:ROW_VERSION 不匹配。 */
public class OptimisticLockConflictException extends DomainException {
    public OptimisticLockConflictException(String message) {
        super(ErrorCode.CONCURRENT_CONFLICT, message);
    }
}
