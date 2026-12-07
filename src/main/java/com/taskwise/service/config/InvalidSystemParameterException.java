package com.taskwise.service.config;

import com.taskwise.common.error.ErrorCode;
import com.taskwise.common.exception.DomainException;

/** 参数名未知、类型不符或超出取值范围(需求 27.4)。 */
public class InvalidSystemParameterException extends DomainException {
    public InvalidSystemParameterException(String message, String parameter, String validRange) {
        super(ErrorCode.VALIDATION_ERROR, message);
        with("parameter", parameter);
        with("validRange", validRange);
    }
}
