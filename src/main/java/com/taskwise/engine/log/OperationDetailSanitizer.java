package com.taskwise.engine.log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * OPERATION_DETAIL 的脱敏与字段级变更构造(需求 22.5、22.7)。纯函数,无状态,不依赖 Spring。
 *
 * <p>字段名规范化(转小写并去掉非字母数字字符)后,包含下列任一片段即视为敏感字段:
 * 密码、令牌(访问/刷新令牌)、密钥。敏感字段的值(无论是标量、数组还是对象)整体替换为 {@link #MASK},
 * 因此原值不会出现在返回结果中。宁可多掩码也不漏掩码。
 */
public final class OperationDetailSanitizer {

    /** 固定掩码。 */
    public static final String MASK = "******";

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private static final List<String> SENSITIVE_FRAGMENTS = List.of(
            "password", "passwd", "pwd", "token", "secret", "credential", "authorization",
            "apikey", "accesskey", "privatekey", "signingkey", "encryptionkey", "secretkey");

    private OperationDetailSanitizer() {
    }

    /** 字段名是否属于密码、令牌或密钥类敏感字段。 */
    public static boolean isSensitive(String fieldName) {
        if (fieldName == null) {
            return false;
        }
        StringBuilder sb = new StringBuilder(fieldName.length());
        for (int i = 0; i < fieldName.length(); i++) {
            char c = fieldName.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        String normalized = sb.toString().toLowerCase(Locale.ROOT);
        for (String fragment : SENSITIVE_FRAGMENTS) {
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    /** 深拷贝并对所有层级的敏感字段值打掩码;入参不被修改,null 返回 null。 */
    public static JsonNode sanitize(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            ObjectNode out = NODES.objectNode();
            Iterator<Map.Entry<String, JsonNode>> it = node.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                if (isSensitive(e.getKey())) {
                    out.put(e.getKey(), MASK);
                } else {
                    out.set(e.getKey(), sanitize(e.getValue()));
                }
            }
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = NODES.arrayNode();
            for (JsonNode child : node) {
                out.add(sanitize(child));
            }
            return out;
        }
        return node.deepCopy();
    }

    /** 单个字段的变更项 {field, before, after};敏感字段的前后值都以掩码记录(仍保留"该字段被修改"这一事实)。 */
    public static ObjectNode fieldChange(String field, JsonNode before, JsonNode after) {
        ObjectNode change = NODES.objectNode();
        change.put("field", field);
        if (isSensitive(field)) {
            change.put("before", MASK);
            change.put("after", MASK);
        } else {
            change.set("before", before == null ? NODES.nullNode() : sanitize(before));
            change.set("after", after == null ? NODES.nullNode() : sanitize(after));
        }
        return change;
    }

    /**
     * 比较修改前后的对象,返回每个值发生变化的字段的变更项数组;字段按"先 before 后 after 新增"的顺序。
     * 任一方不是对象(含 null)时按空对象处理。
     */
    public static ArrayNode diff(JsonNode before, JsonNode after) {
        ObjectNode b = before != null && before.isObject() ? (ObjectNode) before : NODES.objectNode();
        ObjectNode a = after != null && after.isObject() ? (ObjectNode) after : NODES.objectNode();
        Set<String> names = new LinkedHashSet<>();
        b.fieldNames().forEachRemaining(names::add);
        a.fieldNames().forEachRemaining(names::add);
        ArrayNode changes = NODES.arrayNode();
        for (String name : names) {
            JsonNode bv = b.get(name);
            JsonNode av = a.get(name);
            if (!sameValue(bv, av)) {
                changes.add(fieldChange(name, bv, av));
            }
        }
        return changes;
    }

    /** 把任意标量值转成 JSON 节点(用于系统参数等 Object 型值)。 */
    public static JsonNode toNode(Object value) {
        if (value == null) {
            return NODES.nullNode();
        }
        if (value instanceof JsonNode n) {
            return n;
        }
        if (value instanceof Boolean x) {
            return NODES.booleanNode(x);
        }
        if (value instanceof Integer x) {
            return NODES.numberNode(x);
        }
        if (value instanceof Long x) {
            return NODES.numberNode(x);
        }
        if (value instanceof Double x) {
            return NODES.numberNode(x);
        }
        return NODES.textNode(String.valueOf(value));
    }

    private static boolean sameValue(JsonNode a, JsonNode b) {
        boolean aNull = a == null || a.isNull();
        boolean bNull = b == null || b.isNull();
        if (aNull || bNull) {
            return aNull && bNull;
        }
        return a.equals(b);
    }
}
