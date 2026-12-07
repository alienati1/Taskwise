package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

/** 需求 1.8:修改/删除只追加表或不可变字段。 */
public class AppendOnlyViolationException extends DomainException {
    public AppendOnlyViolationException(String message) {
        super(ErrorCode.APPEND_ONLY_VIOLATION, message);
    }
}
