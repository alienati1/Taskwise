package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/**
 * 当前请求线程内的字段级变更收集器(需求 22.7)。服务层在修改对象内容字段时调用
 * {@link #recordChange} 或 {@link #recordDiff};Controller 切面在请求结束时取出并写入 OPERATION_DETAIL。
 * 没有活动请求(切面未开启收集)时调用为空操作,因此服务层可无条件调用。
 */
public final class OperationChangeCollector {

    private static final ThreadLocal<ArrayNode> CURRENT = new ThreadLocal<>();

    private OperationChangeCollector() {
    }

    /** 开启收集(切面调用),丢弃该线程上遗留的内容。 */
    static void begin() {
        CURRENT.set(JsonNodeFactory.instance.arrayNode());
    }

    /** 取出并清除收集结果;未开启时返回空数组。 */
    static ArrayNode drain() {
        ArrayNode changes = CURRENT.get();
        CURRENT.remove();
        return changes != null ? changes : JsonNodeFactory.instance.arrayNode();
    }

    /** 记录一个字段的修改前后值;敏感字段自动掩码。值未变化时不记录。 */
    public static void recordChange(String field, Object before, Object after) {
        ArrayNode changes = CURRENT.get();
        if (changes == null) {
            return;
        }
        JsonNode b = OperationDetailSanitizer.toNode(before);
        JsonNode a = OperationDetailSanitizer.toNode(after);
        if (!b.equals(a)) {
            changes.add(OperationDetailSanitizer.fieldChange(field, b, a));
        }
    }

    /** 比较修改前后的对象快照,为每个被修改字段记录一项。 */
    public static void recordDiff(JsonNode before, JsonNode after) {
        ArrayNode changes = CURRENT.get();
        if (changes == null) {
            return;
        }
        changes.addAll(OperationDetailSanitizer.diff(before, after));
    }
}
