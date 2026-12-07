package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;

/** 登录失败(账号或密码错误、账号已停用)。 */
public class AuthenticationFailedException extends DomainException {
    public AuthenticationFailedException(String message) {
        super(ErrorCode.AUTHENTICATION_FAILED, message);
    }
}
