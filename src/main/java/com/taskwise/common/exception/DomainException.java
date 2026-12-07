package com.taskwise.common.exception;

import com.taskwise.common.error.ErrorCode;
import java.util.LinkedHashMap;
import java.util.Map;

/** 领域异常基类。业务代码只抛出领域异常,不直接操作 HTTP 状态码。 */
public abstract class DomainException extends RuntimeException {
    private final ErrorCode code;
    private final Map<String, Object> details = new LinkedHashMap<>();

    protected DomainException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    @SuppressWarnings("unchecked")
    public <T extends DomainException> T with(String key, Object value) {
        details.put(key, value);
        return (T) this;
    }
}
