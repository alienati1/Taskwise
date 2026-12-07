package com.taskwise.engine.log;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;

class OperationDetailSanitizerTest {

    private static final ObjectMapper M = new ObjectMapper();

    private static JsonNode json(String s) throws Exception {
        return M.readTree(s);
    }

    @Test
    void masksPasswordTokenAndKeyFieldsAtAnyDepth() throws Exception {
        JsonNode in = json("{\"accountName\":\"bob\",\"password\":\"p@ss\",\"user_password\":\"x\","
                + "\"auth\":{\"accessToken\":\"a\",\"refresh-token\":\"r\",\"items\":[{\"apiKey\":\"k\",\"n\":1}]},"
                + "\"secretKey\":\"s\"}");

        JsonNode out = OperationDetailSanitizer.sanitize(in);

        assertThat(out.get("accountName").asText()).isEqualTo("bob");
        assertThat(out.get("password").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(out.get("user_password").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(out.get("auth").get("accessToken").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(out.get("auth").get("refresh-token").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(out.get("auth").get("items").get(0).get("apiKey").asText())
                .isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(out.get("auth").get("items").get(0).get("n").asInt()).isEqualTo(1);
        assertThat(out.get("secretKey").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        String text = out.toString();
        assertThat(text).doesNotContain("p@ss", "\"a\"", "\"r\"", "\"k\"", "\"s\"");
    }

    @Test
    void sanitizeDoesNotMutateInput() throws Exception {
        JsonNode in = json("{\"password\":\"p\"}");
        OperationDetailSanitizer.sanitize(in);
        assertThat(in.get("password").asText()).isEqualTo("p");
    }

    @Test
    void nonSensitiveNamesAreKept() {
        assertThat(OperationDetailSanitizer.isSensitive("storageKey")).isFalse();
        assertThat(OperationDetailSanitizer.isSensitive("title")).isFalse();
        assertThat(OperationDetailSanitizer.isSensitive("USER_PASSWORD")).isTrue();
        assertThat(OperationDetailSanitizer.isSensitive("JWT_SECRET")).isTrue();
    }

    @Test
    void diffRecordsOnlyChangedFieldsWithBeforeAndAfter() throws Exception {
        JsonNode before = json("{\"title\":\"a\",\"priority\":1,\"same\":true}");
        JsonNode after = json("{\"title\":\"b\",\"priority\":1,\"same\":true,\"desc\":\"new\"}");

        ArrayNode changes = OperationDetailSanitizer.diff(before, after);

        assertThat(changes).hasSize(2);
        assertThat(changes.get(0).get("field").asText()).isEqualTo("title");
        assertThat(changes.get(0).get("before").asText()).isEqualTo("a");
        assertThat(changes.get(0).get("after").asText()).isEqualTo("b");
        assertThat(changes.get(1).get("field").asText()).isEqualTo("desc");
        assertThat(changes.get(1).get("before").isNull()).isTrue();
        assertThat(changes.get(1).get("after").asText()).isEqualTo("new");
    }

    @Test
    void diffMasksSensitiveFieldValuesButStillReportsTheChange() throws Exception {
        ArrayNode changes = OperationDetailSanitizer.diff(
                json("{\"userPassword\":\"old\"}"), json("{\"userPassword\":\"new\"}"));

        assertThat(changes).hasSize(1);
        assertThat(changes.get(0).get("before").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(changes.get(0).get("after").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(changes.toString()).doesNotContain("old", "new");
    }

    @Test
    void toNodeHandlesScalars() {
        assertThat(OperationDetailSanitizer.toNode(null).isNull()).isTrue();
        assertThat(OperationDetailSanitizer.toNode(5).asInt()).isEqualTo(5);
        assertThat(OperationDetailSanitizer.toNode(true).asBoolean()).isTrue();
        assertThat(OperationDetailSanitizer.toNode("x").asText()).isEqualTo("x");
    }
}
