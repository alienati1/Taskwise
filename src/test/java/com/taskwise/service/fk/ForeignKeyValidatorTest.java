package com.taskwise.service.fk;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

import com.taskwise.common.exception.ReferentialIntegrityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ForeignKeyValidatorTest {

    /** 内存查询:key 为 "TABLE:id",value 为项目 ID。记录查询次数以验证 NULL 不触发查询。 */
    private static class FakeLookup implements ReferenceLookup {
        final Map<String, Long> rows;
        final List<String> calls = new ArrayList<>();

        FakeLookup(Map<String, Long> rows) {
            this.rows = rows;
        }

        @Override
        public Optional<ReferenceInfo> find(String table, Long id) {
            String key = table + ":" + id;
            calls.add(key);
            return rows.containsKey(key) ? Optional.of(new ReferenceInfo(rows.get(key))) : Optional.empty();
        }
    }

    @Test
    void whitelistHasFifteenColumns() {
        assertThat(ForeignKeyValidator.NULLABLE_FOREIGN_KEYS).hasSize(15);
    }

    @Test
    void nullOnNullableColumnAcceptedWithoutLookup() {
        FakeLookup lookup = new FakeLookup(Map.of());
        ForeignKeyValidator v = new ForeignKeyValidator(lookup);
        v.validate(List.of(ForeignKeyField.omitted("STORY", "SPRINT_ID", "SPRINT", true)), 1L);
        assertThat(lookup.calls).isEmpty();
    }

    @Test
    void nullOnRequiredColumnRejectedWithColumnName() {
        ForeignKeyValidator v = new ForeignKeyValidator(new FakeLookup(Map.of()));
        assertThatThrownBy(() -> v.validate(
                List.of(ForeignKeyField.omitted("STORY", "REQUIREMENT_ID", "REQUIREMENT", true)), 1L))
                .isInstanceOf(ReferentialIntegrityException.class)
                .hasMessageContaining("STORY.REQUIREMENT_ID");
    }

    @Test
    void missingReferenceRejected() {
        ForeignKeyValidator v = new ForeignKeyValidator(new FakeLookup(Map.of()));
        assertThatThrownBy(() -> v.validate(
                List.of(new ForeignKeyField("BUG", "STORY_ID", "STORY", 9L, true)), 1L))
                .isInstanceOf(ReferentialIntegrityException.class)
                .hasMessageContaining("BUG.STORY_ID");
    }

    @Test
    void crossProjectReferenceRejected() {
        ForeignKeyValidator v = new ForeignKeyValidator(new FakeLookup(Map.of("STORY:9", 2L)));
        assertThatThrownBy(() -> v.validate(
                List.of(new ForeignKeyField("BUG", "STORY_ID", "STORY", 9L, true)), 1L))
                .isInstanceOf(ReferentialIntegrityException.class)
                .hasMessageContaining("BUG.STORY_ID");
    }

    @Test
    void existingSameProjectReferenceAccepted() {
        ForeignKeyValidator v = new ForeignKeyValidator(new FakeLookup(Map.of("STORY:9", 1L)));
        assertThatCode(() -> v.validate(
                List.of(new ForeignKeyField("BUG", "STORY_ID", "STORY", 9L, true)), 1L))
                .doesNotThrowAnyException();
    }

    @Test
    void nonProjectScopedReferenceOnlyChecksExistence() {
        ForeignKeyValidator v = new ForeignKeyValidator(new FakeLookup(Map.of("DEP:3", 7L)));
        assertThatCode(() -> v.validate(
                List.of(new ForeignKeyField("USER", "DEP_ID", "DEP", 3L, false)), 1L))
                .doesNotThrowAnyException();
    }
}
