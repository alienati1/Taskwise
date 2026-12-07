package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

/** 需求 16.2、20.18:状态变更或 Status_Log 写入失败,事务整体回滚。 */
public class StatusTransitionFailedException extends DomainException {
    public StatusTransitionFailedException(String message, Throwable cause) {
        super(ErrorCode.INTERNAL_ERROR, message);
        initCause(cause);
    }
}
