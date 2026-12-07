package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Validates: Requirements 27.4, 27.5
 */
class SystemParameterPropertyTest {

    private static final long ADMIN = 1L;

    private static int min(SystemParameter p) {
        switch (p) {
            case SPRINT_MAX_ACTIVE_COUNT: return 1;
            case NOTIFY_MAX_RETRY_COUNT: return 0;
            case ATTACHMENT_UNBOUND_TTL_HOUR: return 1;
            default: throw new IllegalArgumentException(p.name());
        }
    }

    private static int max(SystemParameter p) {
        switch (p) {
            case SPRINT_MAX_ACTIVE_COUNT: return 100;
            case NOTIFY_MAX_RETRY_COUNT: return 10;
            case ATTACHMENT_UNBOUND_TTL_HOUR: return 720;
            default: throw new IllegalArgumentException(p.name());
        }
    }

    private static SystemParameterService newService(List<Object> events) {
        return new SystemParameterService(id -> id == ADMIN, events::add,
                Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Provide
    Arbitrary<SystemParameter> intParams() {
        return Arbitraries.of(SystemParameter.SPRINT_MAX_ACTIVE_COUNT,
                SystemParameter.NOTIFY_MAX_RETRY_COUNT,
                SystemParameter.ATTACHMENT_UNBOUND_TTL_HOUR);
    }

    @Provide
    Arbitrary<SystemParameter> anyParam() {
        return Arbitraries.of(SystemParameter.values());
    }

    /** 越界整数、类型不符的值都被拒绝,且原值保持不变、不发布事件。 */
    // Feature: taskwise-core, Property 72: 系统参数的范围校验与生效时点
    @Property
    void invalidSubmissionsAreRejectedAndOldValueKept(
            @ForAll("intParams") SystemParameter p,
            @ForAll boolean above,
            @ForAll("offsets") int offset,
            @ForAll("wrongTypes") Object wrongType) {
        List<Object> events = new ArrayList<>();
        SystemParameterService service = newService(events);
        Map<SystemParameter, Object> before = service.getAll();

        Object outOfRange = above ? (Object) (max(p) + offset) : (Object) (min(p) - offset);
        assertThatThrownBy(() -> service.update(ADMIN, p.name(), outOfRange))
                .isInstanceOf(InvalidSystemParameterException.class);
        assertThatThrownBy(() -> service.update(ADMIN, p.name(), wrongType))
                .isInstanceOf(InvalidSystemParameterException.class);

        assertThat(service.getAll()).isEqualTo(before);
        assertThat(events).isEmpty();
    }

    @Provide
    Arbitrary<Integer> offsets() {
        return Arbitraries.integers().between(1, 100000);
    }

    @Provide
    Arbitrary<Object> wrongTypes() {
        return Arbitraries.oneOf(
                Arbitraries.strings().map(s -> (Object) s),
                Arbitraries.doubles().map(d -> (Object) d),
                Arbitraries.of(true, false).map(b -> (Object) b));
    }

    @Property
    void booleanParamRejectsNonBoolean(@ForAll int value) {
        List<Object> events = new ArrayList<>();
        SystemParameterService service = newService(events);
        assertThatThrownBy(() -> service.update(
                ADMIN, SystemParameter.RELEASE_REQUIRE_STORY_DONE_FLAG.name(), value))
                .isInstanceOf(InvalidSystemParameterException.class);
        assertThat(service.releaseRequireStoryDone()).isTrue();
        assertThat(events).isEmpty();
    }

    /** 范围内的合法值被接受;修改后读取得到新值,修改前已取得的结果不变。 */
    // Feature: taskwise-core, Property 72: 系统参数的范围校验与生效时点
    @Property
    void validUpdateAffectsOnlyLaterReads(
            @ForAll("intParams") SystemParameter p,
            @ForAll("fraction") double f) {
        List<Object> events = new ArrayList<>();
        SystemParameterService service = newService(events);
        int newValue = min(p) + (int) Math.round(f * (max(p) - min(p)));

        Object earlierResult = service.get(p);
        Map<SystemParameter, Object> earlierSnapshot = service.getAll();

        service.update(ADMIN, p.name(), newValue);

        assertThat(service.get(p)).isEqualTo(newValue);
        assertThat(earlierResult).isEqualTo(p.defaultValue());
        assertThat(earlierSnapshot.get(p)).isEqualTo(p.defaultValue());
        for (SystemParameter other : SystemParameter.values()) {
            if (other != p) {
                assertThat(service.get(other)).isEqualTo(other.defaultValue());
            }
        }
        assertThat(events).hasSize(1);
    }

    @Provide
    Arbitrary<Double> fraction() {
        return Arbitraries.doubles().between(0.0, 1.0);
    }

    @Property
    void booleanUpdateTakesEffectForLaterReads(@ForAll boolean value) {
        SystemParameterService service = newService(new ArrayList<>());
        boolean earlier = service.releaseRequireStoryDone();
        service.update(ADMIN, SystemParameter.RELEASE_REQUIRE_STORY_DONE_FLAG.name(), value);
        assertThat(service.releaseRequireStoryDone()).isEqualTo(value);
        assertThat(earlier).isTrue();
    }
}
