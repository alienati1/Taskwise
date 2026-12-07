package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

/** 业务校验失败(如部门必填、取值非法),details 中带出具体字段。 */
public class ValidationFailedException extends DomainException {
    public ValidationFailedException(String message, String field) {
        super(ErrorCode.VALIDATION_ERROR, message);
        with("field", field);
    }
}
