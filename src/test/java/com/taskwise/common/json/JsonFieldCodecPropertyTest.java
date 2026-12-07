package com.taskwise.common.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskwise.common.exception.InvalidJsonException;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Validates: Requirements 29.1, 29.2, 29.3, 29.4, 29.5, 29.6
 */
class JsonFieldCodecPropertyTest {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final JsonFieldCodec CODEC = new JsonFieldCodec();
    private static final List<String> FIELDS = List.of(
            "STORY_CHANGE_SNAPSHOT", "OPERATION_DETAIL",
            "ATTACHMENT_COMPRESS_PARAM", "STATUS_TRANSITION_RULE_PARAM");

    // ---------- generators ----------

    @Provide
    Arbitrary<String> fields() {
        return Arbitraries.of(FIELDS);
    }

    private static Arbitrary<String> texts() {
        return Arbitraries.strings()
                .withChars("abcXYZ019 _-\"\\/\n\t\u00e9\u4e2d\u6587")
                .ofMaxLength(10);
    }

    private static Arbitrary<JsonNode> leaves() {
        return Arbitraries.oneOf(
                Arbitraries.just((JsonNode) F.nullNode()),
                Arbitraries.of(true, false).map(b -> (JsonNode) F.booleanNode(b)),
                Arbitraries.integers().map(i -> (JsonNode) F.numberNode(i.intValue())),
                texts().map(s -> (JsonNode) F.textNode(s)));
    }

    private static Arbitrary<JsonNode> values(int depth) {
        if (depth <= 0) {
            return leaves();
        }
        Arbitrary<JsonNode> child = Arbitraries.lazy(() -> values(depth - 1));
        Arbitrary<JsonNode> arrays = child.list().ofMaxSize(4).map(l -> {
            ArrayNode a = F.arrayNode();
            l.forEach(a::add);
            return (JsonNode) a;
        });
        return Arbitraries.oneOf(leaves(), objects(depth - 1), arrays);
    }

    private static Arbitrary<JsonNode> objects(int depth) {
        Arbitrary<String> keys = Arbitraries.strings().withChars("abcdefg_\u4e2d\"").ofMinLength(1).ofMaxLength(5);
        Arbitrary<JsonNode> child = Arbitraries.lazy(() -> values(depth));
        return Arbitraries.maps(keys, child).ofMaxSize(4).map(m -> {
            ObjectNode o = F.objectNode();
            m.forEach(o::set);
            return (JsonNode) o;
        });
    }

    @Provide
    Arbitrary<JsonNode> jsonObjects() {
        return objects(3);
    }

    // ---------- round trip (29.1, 29.2, 29.6) ----------

    // Feature: taskwise-core, Property 73: JSON 字段的往返一致性与非法输入拒绝
    @Property
    void roundTripPreservesTree(@ForAll("fields") String field, @ForAll("jsonObjects") JsonNode obj) {
        String text = CODEC.serialize(field, obj);
        assertThat(CODEC.parseForWrite(field, text)).isEqualTo(obj);
        assertThat(CODEC.parseStored(field, text)).isEqualTo(obj);

        // 空白差异不影响解析结果
        String padded = "  \n" + text + "\t \n";
        assertThat(CODEC.parseForWrite(field, padded)).isEqualTo(obj);

        // 规范化后的文本再解析仍等价
        assertThat(CODEC.parseStored(field, CODEC.validateAndNormalize(field, padded))).isEqualTo(obj);
    }

    // ---------- rejection (29.3, 29.4, 29.5) ----------

    // Feature: taskwise-core, Property 73: JSON 字段的往返一致性与非法输入拒绝
    @Property
    void emptyOrBlankRejected(@ForAll("fields") String field,
            @ForAll("blankTexts") String blank) {
        assertRejected(field, blank, InvalidJsonException.Reason.EMPTY);
        assertThatThrownBy(() -> CODEC.parseForWrite(field, null)).isInstanceOf(InvalidJsonException.class);
        assertThatThrownBy(() -> CODEC.serialize(field, null)).isInstanceOf(InvalidJsonException.class);
    }

    @Provide
    Arbitrary<String> blankTexts() {
        return Arbitraries.strings().withChars(' ', '\t', '\n', '\r').ofMaxLength(10);
    }

    // Feature: taskwise-core, Property 73: JSON 字段的往返一致性与非法输入拒绝
    @Property
    void syntaxErrorsRejected(@ForAll("fields") String field, @ForAll("jsonObjects") JsonNode obj) {
        String text = CODEC.format(obj);
        // 截断末尾的 '}'
        assertRejected(field, text.substring(0, text.length() - 1), InvalidJsonException.Reason.SYNTAX);
        // 多余的尾部内容
        assertRejected(field, text + "}", InvalidJsonException.Reason.SYNTAX);
        assertRejected(field, text + " x", InvalidJsonException.Reason.SYNTAX);
        // 缺失引号 / 非法字面量
        assertRejected(field, "{a:1}", InvalidJsonException.Reason.SYNTAX);
        assertRejected(field, "{\"a\":1,}", InvalidJsonException.Reason.SYNTAX);
        assertRejected(field, "{\"a\":nul}", InvalidJsonException.Reason.SYNTAX);
    }

    // Feature: taskwise-core, Property 73: JSON 字段的往返一致性与非法输入拒绝
    @Property(tries = 5)
    void oversizeRejectedAndBoundaryAccepted(@ForAll("fields") String field) {
        int max = JsonFieldCodec.MAX_BYTES;
        // {"k":"aaa..."} 总字节数 = 8 + n
        String over = jsonOfBytes(max + 1);
        assertThat(over.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(max + 1);
        assertRejected(field, over, InvalidJsonException.Reason.OVERSIZE);

        // 多字节字符:字符数不超限但字节数超限
        StringBuilder sb = new StringBuilder("{\"k\":\"");
        while (sb.length() < max / 3 + 10) {
            sb.append('\u4e2d');
        }
        sb.append("\"}");
        assertRejected(field, sb.toString(), InvalidJsonException.Reason.OVERSIZE);

        // 序列化路径同样拒绝超限对象
        ObjectNode big = F.objectNode();
        big.put("k", "a".repeat(max));
        assertThatThrownBy(() -> CODEC.serialize(field, big))
                .isInstanceOfSatisfying(InvalidJsonException.class, e -> {
                    assertThat(e.getDetails()).containsEntry("field", field);
                    assertThat(e.getDetails()).containsEntry("reason", "OVERSIZE");
                });

        // 恰好 1 MB 被接受
        String exact = jsonOfBytes(max);
        assertThatCode(() -> CODEC.parseForWrite(field, exact)).doesNotThrowAnyException();
    }

    private static String jsonOfBytes(int bytes) {
        return "{\"k\":\"" + "a".repeat(bytes - 8) + "\"}";
    }

    // ---------- stored content unreadable (29.6) ----------

    // Feature: taskwise-core, Property 73: JSON 字段的往返一致性与非法输入拒绝
    @Property
    void unparsableStoredContentReportsFieldAndReason(@ForAll("fields") String field,
            @ForAll("jsonObjects") JsonNode obj) {
        String stored = CODEC.format(obj);
        String corrupted = stored.substring(0, stored.length() - 1);
        String before = corrupted;
        assertThatThrownBy(() -> CODEC.parseStored(field, corrupted))
                .isInstanceOfSatisfying(InvalidJsonException.class, e -> {
                    assertThat(e.getDetails()).containsEntry("field", field);
                    assertThat(e.getDetails()).containsEntry("reason", "SYNTAX");
                });
        assertThat(corrupted).isEqualTo(before);
    }

    private static void assertRejected(String field, String input, InvalidJsonException.Reason reason) {
        assertThatThrownBy(() -> CODEC.parseForWrite(field, input))
                .isInstanceOfSatisfying(InvalidJsonException.class, e -> {
                    assertThat(e.getDetails()).containsEntry("field", field);
                    assertThat(e.getDetails()).containsEntry("reason", reason.name());
                });
    }
}
