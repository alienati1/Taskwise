package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.PermissionDeniedException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SystemParameterServiceTest {

    private static final long ADMIN = 1L;
    private static final long USER = 2L;

    private final List<Object> events = new ArrayList<>();
    private final Clock clock = Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final SystemParameterService service =
            new SystemParameterService(id -> id == ADMIN, events::add, clock);

    @Test
    void defaultsMatchSpec() {
        assertThat(service.sprintMaxActiveCount()).isEqualTo(1);
        assertThat(service.releaseRequireStoryDone()).isTrue();
        assertThat(service.notifyMaxRetryCount()).isEqualTo(3);
        assertThat(service.attachmentUnboundTtlHour()).isEqualTo(24);
    }

    @Test
    void adminUpdateSavesValueAndPublishesConfigEvent() {
        service.update(ADMIN, "NOTIFY_MAX_RETRY_COUNT", 5);

        assertThat(service.notifyMaxRetryCount()).isEqualTo(5);
        assertThat(events).containsExactly(new SystemParameterChangedEvent(
                ADMIN, "NOTIFY_MAX_RETRY_COUNT", 3, 5, clock.instant()));
    }

    @Test
    void boundariesAreAccepted() {
        service.update(ADMIN, "SPRINT_MAX_ACTIVE_COUNT", 100);
        service.update(ADMIN, "NOTIFY_MAX_RETRY_COUNT", 0);
        service.update(ADMIN, "ATTACHMENT_UNBOUND_TTL_HOUR", 720L);
        assertThat(service.sprintMaxActiveCount()).isEqualTo(100);
        assertThat(service.notifyMaxRetryCount()).isZero();
        assertThat(service.attachmentUnboundTtlHour()).isEqualTo(720);
    }

    @Test
    void nonAdminIsRejectedAndValueUnchanged() {
        assertThatThrownBy(() -> service.update(USER, "SPRINT_MAX_ACTIVE_COUNT", 2))
                .isInstanceOf(PermissionDeniedException.class);
        assertThat(service.sprintMaxActiveCount()).isEqualTo(1);
        assertThat(events).isEmpty();
    }

    @Test
    void invalidTypeOrRangeIsRejectedAndValueUnchanged() {
        assertInvalid("SPRINT_MAX_ACTIVE_COUNT", 0);
        assertInvalid("SPRINT_MAX_ACTIVE_COUNT", 101);
        assertInvalid("NOTIFY_MAX_RETRY_COUNT", -1);
        assertInvalid("NOTIFY_MAX_RETRY_COUNT", 11);
        assertInvalid("ATTACHMENT_UNBOUND_TTL_HOUR", 721);
        assertInvalid("ATTACHMENT_UNBOUND_TTL_HOUR", "24");
        assertInvalid("ATTACHMENT_UNBOUND_TTL_HOUR", 1.5);
        assertInvalid("RELEASE_REQUIRE_STORY_DONE_FLAG", 1);
        assertInvalid("SPRINT_MAX_ACTIVE_COUNT", null);
        assertInvalid("UNKNOWN_PARAM", 1);
        assertThat(service.getAll().values()).containsExactly(1, true, 3, 24);
        assertThat(events).isEmpty();
    }

    @Test
    void publishFailureRollsBackValue() {
        SystemParameterService failing = new SystemParameterService(id -> true, e -> {
            throw new IllegalStateException("boom");
        }, clock);
        assertThatThrownBy(() -> failing.update(ADMIN, "RELEASE_REQUIRE_STORY_DONE_FLAG", false))
                .isInstanceOf(IllegalStateException.class);
        assertThat(failing.releaseRequireStoryDone()).isTrue();
    }

    private void assertInvalid(String name, Object value) {
        assertThatThrownBy(() -> service.update(ADMIN, name, value))
                .isInstanceOf(InvalidSystemParameterException.class);
    }
}
