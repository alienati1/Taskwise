package com.taskwise.service.fk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.ReferentialIntegrityException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * 外键可空性白名单属性测试。
 *
 * <p>**Validates: Requirements 28.1, 28.2, 28.4**
 */
class ForeignKeyNullabilityPropertyTest {

    /** 不在需求 28.1 白名单内的外键列(不可空)。 */
    private static final List<String> REQUIRED_COLUMNS = List.of(
            "STORY.REQUIREMENT_ID",
            "STORY.PROJECT_ID",
            "BUG.PROJECT_ID",
            "BUG.REPORTER_ID",
            "REQUIREMENT.PROJECT_ID",
            "TEST_CASE_RUN.TEST_CASE_ID",
            "ATTACHMENT.PROJECT_ID",
            "PROJECT_MEMBER.USER_ID");

    private static final long OWNER_PROJECT = 1L;

    /** 记录查询次数的内存查询:任意 id 的引用都存在,项目由 existsInProject 决定。 */
    private static final class CountingLookup implements ReferenceLookup {
        final boolean exists;
        final long projectId;
        int calls = 0;

        CountingLookup(boolean exists, long projectId) {
            this.exists = exists;
            this.projectId = projectId;
        }

        @Override
        public Optional<ReferenceInfo> find(String table, Long id) {
            calls++;
            return exists ? Optional.of(new ReferenceInfo(projectId)) : Optional.empty();
        }
    }

    @Provide
    Arbitrary<String> nullableColumns() {
        return Arbitraries.of(new ArrayList<>(ForeignKeyValidator.NULLABLE_FOREIGN_KEYS));
    }

    @Provide
    Arbitrary<String> requiredColumns() {
        return Arbitraries.of(REQUIRED_COLUMNS);
    }

    private static ForeignKeyField field(String qualified, Long value) {
        String[] parts = qualified.split("\\.", 2);
        return new ForeignKeyField(parts[0], parts[1], "TARGET", value, true);
    }

    // Feature: taskwise-core, Property 10: 外键可空性白名单
    @Property
    void nonWhitelistedColumnRejectsNullOrOmitted(
            @ForAll("requiredColumns") String column, @ForAll boolean omitted) {
        CountingLookup lookup = new CountingLookup(true, OWNER_PROJECT);
        ForeignKeyValidator validator = new ForeignKeyValidator(lookup);
        String[] parts = column.split("\\.", 2);
        ForeignKeyField f = omitted
                ? ForeignKeyField.omitted(parts[0], parts[1], "TARGET", true)
                : field(column, null);

        assertThat(ForeignKeyValidator.isNullable(parts[0], parts[1])).isFalse();
        assertThatThrownBy(() -> validator.validate(List.of(f), OWNER_PROJECT))
                .isInstanceOf(ReferentialIntegrityException.class)
                .hasMessageContaining(column);
    }

    // Feature: taskwise-core, Property 10: 外键可空性白名单
    @Property
    void whitelistedColumnAcceptsNullWithoutLookup(
            @ForAll("nullableColumns") String column, @ForAll boolean omitted, @ForAll boolean refsExist) {
        CountingLookup lookup = new CountingLookup(refsExist, OWNER_PROJECT);
        ForeignKeyValidator validator = new ForeignKeyValidator(lookup);
        String[] parts = column.split("\\.", 2);
        ForeignKeyField f = omitted
                ? ForeignKeyField.omitted(parts[0], parts[1], "TARGET", true)
                : field(column, null);

        assertThat(ForeignKeyValidator.isNullable(parts[0], parts[1])).isTrue();
        assertThatCode(() -> validator.validate(List.of(f), OWNER_PROJECT)).doesNotThrowAnyException();
        assertThat(lookup.calls).isZero();
    }

    // Feature: taskwise-core, Property 10: 外键可空性白名单
    @Property
    void whitelistedColumnWithValueIsCheckedForExistence(
            @ForAll("nullableColumns") String column,
            @ForAll @net.jqwik.api.constraints.LongRange(min = 1, max = 1_000_000) long value,
            @ForAll boolean refExists) {
        CountingLookup lookup = new CountingLookup(refExists, OWNER_PROJECT);
        ForeignKeyValidator validator = new ForeignKeyValidator(lookup);
        ForeignKeyField f = field(column, value);

        if (refExists) {
            assertThatCode(() -> validator.validate(List.of(f), OWNER_PROJECT)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> validator.validate(List.of(f), OWNER_PROJECT))
                    .isInstanceOf(ReferentialIntegrityException.class)
                    .hasMessageContaining(column);
        }
        assertThat(lookup.calls).isEqualTo(1);
    }

    // Feature: taskwise-core, Property 10: 外键可空性白名单
    @Property
    void mixedRequestRejectedIffSomeRequiredColumnIsNull(
            @ForAll("nullableColumns") String nullableCol,
            @ForAll("requiredColumns") String requiredCol,
            @ForAll boolean requiredIsNull) {
        CountingLookup lookup = new CountingLookup(true, OWNER_PROJECT);
        ForeignKeyValidator validator = new ForeignKeyValidator(lookup);
        List<ForeignKeyField> fields = List.of(
                field(nullableCol, null),
                field(requiredCol, requiredIsNull ? null : 5L));

        if (requiredIsNull) {
            assertThatThrownBy(() -> validator.validate(fields, OWNER_PROJECT))
                    .isInstanceOf(ReferentialIntegrityException.class)
                    .hasMessageContaining(requiredCol);
        } else {
            assertThatCode(() -> validator.validate(fields, OWNER_PROJECT)).doesNotThrowAnyException();
        }
    }
}
