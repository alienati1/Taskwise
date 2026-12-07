package com.taskwise.common.json;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.AttributeConverter;

/** 公共基类:写入前校验并以 UTF-8 JSON 文本存储;读取失败抛 InvalidJsonException,不改动存储内容。 */
public abstract class AbstractJsonAttributeConverter implements AttributeConverter<JsonNode, String> {

    private static final JsonFieldCodec CODEC = new JsonFieldCodec();

    private final String fieldName;

    protected AbstractJsonAttributeConverter(String fieldName) {
        this.fieldName = fieldName;
    }

    @Override
    public String convertToDatabaseColumn(JsonNode attribute) {
        if (attribute == null) {
            return null;
        }
        return CODEC.serialize(fieldName, attribute);
    }

    @Override
    public JsonNode convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return CODEC.parseStored(fieldName, dbData);
    }
}
