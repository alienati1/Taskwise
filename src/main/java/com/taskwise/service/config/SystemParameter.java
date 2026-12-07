package com.taskwise.service.config;

import java.math.BigInteger;
import java.util.Optional;

/** 系统参数定义(需求 27.1):类型、取值范围、默认值。 */
public enum SystemParameter {
    SPRINT_MAX_ACTIVE_COUNT(Type.INTEGER, 1, 100, 1),
    RELEASE_REQUIRE_STORY_DONE_FLAG(Type.BOOLEAN, 0, 0, Boolean.TRUE),
    NOTIFY_MAX_RETRY_COUNT(Type.INTEGER, 0, 10, 3),
    ATTACHMENT_UNBOUND_TTL_HOUR(Type.INTEGER, 1, 720, 24);

    public enum Type { INTEGER, BOOLEAN }

    private final Type type;
    private final int min;
    private final int max;
    private final Object defaultValue;

    SystemParameter(Type type, int min, int max, Object defaultValue) {
        this.type = type;
        this.min = min;
        this.max = max;
        this.defaultValue = defaultValue;
    }

    public Type type() {
        return type;
    }

    public Object defaultValue() {
        return defaultValue;
    }

    /** 面向用户的有效取值范围描述。 */
    public String validRange() {
        return type == Type.BOOLEAN ? "true|false" : "integer " + min + ".." + max;
    }

    public static Optional<SystemParameter> byName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        for (SystemParameter p : values()) {
            if (p.name().equals(name)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /**
     * 校验并规范化提交值:INTEGER 参数返回 Integer,BOOLEAN 参数返回 Boolean。
     * 类型不符或越界返回 empty。不做字符串到数值的隐式转换。
     */
    Optional<Object> normalize(Object raw) {
        if (type == Type.BOOLEAN) {
            return raw instanceof Boolean ? Optional.of(raw) : Optional.empty();
        }
        long v;
        if (raw instanceof Integer || raw instanceof Long || raw instanceof Short || raw instanceof Byte) {
            v = ((Number) raw).longValue();
        } else if (raw instanceof BigInteger) {
            BigInteger b = (BigInteger) raw;
            if (b.bitLength() > 31) {
                return Optional.empty();
            }
            v = b.longValue();
        } else {
            return Optional.empty();
        }
        if (v < min || v > max) {
            return Optional.empty();
        }
        return Optional.of((int) v);
    }
}
