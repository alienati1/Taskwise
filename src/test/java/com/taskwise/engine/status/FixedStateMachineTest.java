package com.taskwise.engine.status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.InvalidTransitionException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FixedStateMachineTest {

    private static void assertAllowed(FixedStateMachine m, String... pairs) {
        for (String p : pairs) {
            String[] ft = p.split(">");
            assertThat(m.canTransition(ft[0], ft[1])).as(p).isTrue();
            m.requireTransition(ft[0], ft[1]);
        }
    }

    private static void assertRejected(FixedStateMachine m, List<String> all, String... allowedPairs) {
        List<String> allowed = List.of(allowedPairs);
        for (String f : all) {
            for (String t : all) {
                if (!allowed.contains(f + ">" + t)) {
                    assertThat(m.canTransition(f, t)).as(f + ">" + t).isFalse();
                }
            }
        }
    }

    @Test
    void sprintWhitelist() {
        String[] ok = {"PLANNED>ACTIVE", "ACTIVE>COMPLETED", "PLANNED>CANCELLED", "ACTIVE>CANCELLED"};
        assertAllowed(FixedStateMachine.SPRINT, ok);
        assertRejected(FixedStateMachine.SPRINT, List.of("PLANNED", "ACTIVE", "COMPLETED", "CANCELLED"), ok);
    }

    @Test
    void releaseWhitelist() {
        String[] ok = {"PLANNED>READY", "READY>RELEASED", "RELEASED>ROLLED_BACK", "PLANNED>CANCELLED",
                "READY>CANCELLED"};
        assertAllowed(FixedStateMachine.RELEASE, ok);
        assertRejected(FixedStateMachine.RELEASE,
                List.of("PLANNED", "READY", "RELEASED", "ROLLED_BACK", "CANCELLED"), ok);
        assertThat(FixedStateMachine.RELEASE.canTransition("RELEASED", "CANCELLED")).isFalse();
    }

    @Test
    void taskWhitelistExcludesReopen() {
        String[] ok = {"TODO>IN_PROGRESS", "IN_PROGRESS>DONE", "IN_PROGRESS>BLOCKED", "BLOCKED>IN_PROGRESS",
                "TODO>CANCELLED", "IN_PROGRESS>CANCELLED", "BLOCKED>CANCELLED"};
        assertAllowed(FixedStateMachine.TASK, ok);
        assertRejected(FixedStateMachine.TASK,
                List.of("TODO", "IN_PROGRESS", "BLOCKED", "DONE", "CANCELLED"), ok);
        assertThat(FixedStateMachine.TASK.canTransition("DONE", "IN_PROGRESS")).isFalse();
    }

    @Test
    void testCaseAndReportWhitelist() {
        assertAllowed(FixedStateMachine.TEST_CASE, "DRAFT>READY", "READY>DEPRECATED");
        assertThat(FixedStateMachine.TEST_CASE.canTransition("DRAFT", "DEPRECATED")).isFalse();
        assertThat(FixedStateMachine.TEST_CASE.canTransition("READY", "DRAFT")).isFalse();
        assertThat(FixedStateMachine.TEST_CASE.canTransition("DEPRECATED", "READY")).isFalse();
        assertAllowed(FixedStateMachine.TEST_REPORT, "DRAFT>PUBLISHED");
        assertThat(FixedStateMachine.TEST_REPORT.canTransition("PUBLISHED", "DRAFT")).isFalse();
    }

    @Test
    void rejectionCarriesCurrentAndTarget() {
        assertThatThrownBy(() -> FixedStateMachine.SPRINT.requireTransition("COMPLETED", "ACTIVE"))
                .isInstanceOf(InvalidTransitionException.class)
                .satisfies(e -> {
                    Map<String, Object> d = ((InvalidTransitionException) e).getDetails();
                    assertThat(d).containsEntry("fromStatus", "COMPLETED").containsEntry("toStatus", "ACTIVE");
                    assertThat(e.getMessage()).contains("COMPLETED").contains("ACTIVE");
                });
    }

    @Test
    void nullsAndUnknownAreRejected() {
        assertThat(FixedStateMachine.SPRINT.canTransition(null, "ACTIVE")).isFalse();
        assertThat(FixedStateMachine.SPRINT.canTransition("PLANNED", null)).isFalse();
        assertThat(FixedStateMachine.SPRINT.canTransition("NOPE", "ACTIVE")).isFalse();
    }
}
