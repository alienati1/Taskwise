package com.taskwise.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.service.config.SystemParameterService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

/** Property 8 的补充:Admin 门禁(27.3)与权限点求值器对 PROJECT_CONFIG / PROJECT_EDIT / LOG_VIEW 的门禁。 */
class RbacGatePropertyTest {

    private static final long PROJECT = 10L;
    private static final long ADMIN_ID = 1L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneOffset.UTC);

    private record FakeSource(Set<PermissionCode> granted) implements PermissionDataSource {
        @Override
        public boolean isActiveUser(long userId) {
            return true;
        }

        @Override
        public boolean isOrgAdmin(long userId) {
            return false;
        }

        @Override
        public Set<PermissionCode> projectPermissions(long userId, long projectId) {
            return projectId == PROJECT ? granted : Set.of();
        }
    }

    @Provide
    Arbitrary<Set<PermissionCode>> grants() {
        return Arbitraries.of(PermissionCode.class).set().ofMaxSize(7).map(s -> {
            Set<PermissionCode> e = EnumSet.noneOf(PermissionCode.class);
            e.addAll(s);
            return e;
        });
    }

    @Provide
    Arbitrary<PermissionCode> gatedCodes() {
        return Arbitraries.of(PermissionCode.PROJECT_CONFIG, PermissionCode.PROJECT_EDIT, PermissionCode.LOG_VIEW);
    }

    @Provide
    Arbitrary<String[]> validUpdates() {
        return Arbitraries.of(
                new String[] {"SPRINT_MAX_ACTIVE_COUNT", "5"},
                new String[] {"NOTIFY_MAX_RETRY_COUNT", "7"},
                new String[] {"ATTACHMENT_UNBOUND_TTL_HOUR", "100"},
                new String[] {"RELEASE_REQUIRE_STORY_DONE_FLAG", "false"});
    }

    private static Object valueOf(String[] update) {
        return "false".equals(update[1]) ? (Object) Boolean.FALSE : (Object) Integer.valueOf(update[1]);
    }

    // Feature: taskwise-core, Property 8: 基于权限点的操作门禁(RBAC)
    // **Validates: Requirements 27.3**
    @Property
    void systemParameterUpdateAllowedOnlyForAdminAndDeniedChangesNothing(@ForAll("validUpdates") String[] update,
            @ForAll @net.jqwik.api.constraints.LongRange(min = 0L, max = 3L) long operatorId) {
        List<Object> events = new ArrayList<>();
        SystemParameterService service = new SystemParameterService(id -> id == ADMIN_ID, events::add, CLOCK);
        var before = service.getAll();
        Object value = valueOf(update);

        if (operatorId == ADMIN_ID) {
            assertThatCode(() -> service.update(operatorId, update[0], value)).doesNotThrowAnyException();
            assertThat(events).hasSize(1);
        } else {
            assertThatThrownBy(() -> service.update(operatorId, update[0], value))
                    .isInstanceOf(PermissionDeniedException.class);
            assertThat(service.getAll()).isEqualTo(before);
            assertThat(events).isEmpty();
        }
    }

    // Feature: taskwise-core, Property 8: 基于权限点的操作门禁(RBAC)
    // **Validates: Requirements 19.8, 20.6, 20.7, 22.9, 22.10, 23.2, 24.11, 25.9**
    @Property
    void evaluatorAllowsGatedPermissionIffGranted(@ForAll("grants") Set<PermissionCode> granted,
            @ForAll("gatedCodes") PermissionCode required) {
        var evaluator = new TaskwisePermissionEvaluator(new PermissionChecker(new FakeSource(granted)));
        var auth = new UsernamePasswordAuthenticationToken(new Operator(1L), null, List.of());

        assertThat(evaluator.hasPermission(auth, PROJECT, "PROJECT", required.name()))
                .isEqualTo(granted.contains(required));
        // 其他项目、非 PROJECT 目标类型、匿名调用一律拒绝
        assertThat(evaluator.hasPermission(auth, PROJECT + 1, "PROJECT", required.name())).isFalse();
        assertThat(evaluator.hasPermission(auth, PROJECT, "SPRINT", required.name())).isFalse();
        assertThat(evaluator.hasPermission(null, PROJECT, "PROJECT", required.name())).isFalse();
    }

    // Feature: taskwise-core, Property 8: 基于权限点的操作门禁(RBAC)
    // **Validates: Requirements 20.6, 22.9, 24.11**
    @Property
    void evaluatorDenialDoesNotMutatePermissionData(@ForAll("grants") Set<PermissionCode> granted,
            @ForAll("gatedCodes") PermissionCode required) {
        Set<PermissionCode> snapshot = EnumSet.noneOf(PermissionCode.class);
        snapshot.addAll(granted);
        var evaluator = new TaskwisePermissionEvaluator(new PermissionChecker(new FakeSource(granted)));
        var auth = new UsernamePasswordAuthenticationToken(new Operator(1L), null, List.of());

        evaluator.hasPermission(auth, PROJECT, "PROJECT", required.name());

        assertThat(granted).isEqualTo(snapshot);
    }
}
