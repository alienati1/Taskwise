package com.taskwise.common.json;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.taskwise.common.exception.InvalidJsonException;
import com.taskwise.common.exception.InvalidJsonException.Reason;
import java.nio.charset.StandardCharsets;

/**
 * JSON 字段编解码:UTF-8 序列化、解析、格式化。写入前校验非空、语法合法、不超过 1 MB。
 * 校验失败只抛出异常,不触碰任何已存储内容(Requirements 29.1-29.5)。
 */
public class JsonFieldCodec {

    public static final int MAX_BYTES = 1024 * 1024;

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(JsonParser.Feature.ALLOW_COMMENTS)
            .build();

    /** 校验并解析待写入的 JSON 文本。 */
    public JsonNode parseForWrite(String field, String json) {
        return parse(field, json);
    }

    /** 解析已存储的 JSON 文本;失败抛出含字段名与原因类别的异常。 */
    public JsonNode parseStored(String field, String json) {
        return parse(field, json);
    }

    /** 将内存对象格式化为合法 JSON 文本。 */
    public String format(JsonNode node) {
        try {
            return mapper.writeValueAsString(node);
        } catch (Exception e) {
            throw new IllegalStateException("JSON format failed", e);
        }
    }

    /** 校验内存对象后序列化为可存储的 UTF-8 JSON 文本。 */
    public String serialize(String field, JsonNode node) {
        if (node == null) {
            throw new InvalidJsonException("JSON field " + field + " is empty", field, Reason.EMPTY);
        }
        String text = format(node);
        checkSize(field, text);
        return text;
    }

    /** 校验原始文本并返回规范化后的 JSON 文本。 */
    public String validateAndNormalize(String field, String json) {
        return format(parse(field, json));
    }

    private JsonNode parse(String field, String json) {
        if (json == null || json.isBlank()) {
            throw new InvalidJsonException("JSON field " + field + " is empty", field, Reason.EMPTY);
        }
        checkSize(field, json);
        try {
            JsonNode node = mapper.readTree(json);
            if (node == null || node.isMissingNode()) {
                throw new InvalidJsonException("JSON field " + field + " is empty", field, Reason.EMPTY);
            }
            return node;
        } catch (InvalidJsonException e) {
            throw e;
        } catch (Exception e) {
            throw new InvalidJsonException("JSON field " + field + " has invalid syntax", field, Reason.SYNTAX);
        }
    }

    private void checkSize(String field, String text) {
        // 长度(char)* 3 为 UTF-8 字节上界,仅在可能超限时才精确计算字节数
        if ((long) text.length() * 3 > MAX_BYTES
                && text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new InvalidJsonException("JSON field " + field + " exceeds 1 MB", field, Reason.OVERSIZE);
        }
    }
}
