package com.taskwise.common.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** 统一错误响应:机器可读错误码、用户提示文本、可选结构化细节。 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(String code, String message, Map<String, Object> details) {
    public static ErrorResponse of(ErrorCode code, String message, Map<String, Object> details) {
        return new ErrorResponse(code.name(), message, details == null ? Map.of() : details);
    }
}
