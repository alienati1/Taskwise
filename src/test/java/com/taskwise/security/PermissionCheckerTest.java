package com.taskwise.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.PermissionDeniedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

class PermissionCheckerTest {

    private static final long PROJECT = 10L;

    private record FakeSource(boolean admin, Set<PermissionCode> granted) implements PermissionDataSource {
        @Override
        public boolean isActiveUser(long userId) {
            return true;
        }

        @Override
        public boolean isOrgAdmin(long userId) {
            return admin;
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

    // Feature: taskwise-core, Property 8: 基于权限点的操作门禁(RBAC)
    // **Validates: Requirements 2.7, 3.5, 3.6**
    @Property
    void projectOperationAllowedIffRoleHoldsPermission(@ForAll("grants") Set<PermissionCode> granted,
            @ForAll PermissionCode required) {
        PermissionChecker checker = new PermissionChecker(new FakeSource(false, granted));
        Operator op = new Operator(1L);
        if (granted.contains(required)) {
            assertThatCode(() -> checker.requireProjectPermission(op, PROJECT, required)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> checker.requireProjectPermission(op, PROJECT, required))
                    .isInstanceOf(PermissionDeniedException.class);
        }
    }

    // Feature: taskwise-core, Property 8: 基于权限点的操作门禁(RBAC)
    // **Validates: Requirements 2.7, 3.5, 3.6**
    @Property
    void orgOperationAllowedIffAdminFlag(@ForAll boolean admin, @ForAll("grants") Set<PermissionCode> granted) {
        PermissionChecker checker = new PermissionChecker(new FakeSource(admin, granted));
        Operator op = new Operator(1L);
        if (admin) {
            assertThatCode(() -> checker.requireOrgAdmin(op)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> checker.requireOrgAdmin(op)).isInstanceOf(PermissionDeniedException.class);
        }
    }

    @Test
    void nonMemberAndOtherProjectAreDenied() {
        PermissionChecker checker = new PermissionChecker(new FakeSource(true, EnumSet.allOf(PermissionCode.class)));
        assertThat(checker.hasProjectPermission(1L, PROJECT + 1, PermissionCode.PROJECT_VIEW)).isFalse();
    }

    @Test
    void orgAdminDoesNotImplyProjectPermission() {
        PermissionChecker checker = new PermissionChecker(new FakeSource(true, Set.of()));
        assertThat(checker.hasProjectPermission(1L, PROJECT, PermissionCode.PROJECT_EDIT)).isFalse();
    }

    @Test
    void operatorNameIsNumericUserId() {
        assertThat(new Operator(42L).getName()).isEqualTo("42");
    }

    @Test
    void evaluatorHandlesProjectAndOrgTargets() {
        var checker = new PermissionChecker(new FakeSource(true, EnumSet.of(PermissionCode.PROJECT_EDIT)));
        var evaluator = new TaskwisePermissionEvaluator(checker);
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                new Operator(1L), null, java.util.List.of());
        assertThat(evaluator.hasPermission(auth, 10L, "PROJECT", "PROJECT_EDIT")).isTrue();
        assertThat(evaluator.hasPermission(auth, 10L, "PROJECT", "PROJECT_DELETE")).isFalse();
        assertThat(evaluator.hasPermission(auth, 10L, "PROJECT", "BOGUS")).isFalse();
        assertThat(evaluator.hasPermission(auth, null, "USER_ADMIN")).isTrue();
        assertThat(evaluator.hasPermission(null, 10L, "PROJECT", "PROJECT_EDIT")).isFalse();
    }

    @Test
    void jwtRoundTripAndRejection() {
        byte[] secret = "0123456789abcdef0123456789abcdef".getBytes();
        Instant t0 = Instant.parse("2024-01-01T00:00:00Z");
        JwtService jwt = new JwtService(secret, Duration.ofMinutes(10), Clock.fixed(t0, ZoneOffset.UTC));
        String token = jwt.issue(7L);
        assertThat(jwt.parseUserId(token)).contains(7L);

        // 篡改签名
        int sigStart = token.lastIndexOf('.') + 1;
        char first = token.charAt(sigStart);
        String tampered = token.substring(0, sigStart) + (first == 'A' ? 'B' : 'A') + token.substring(sigStart + 1);
        assertThat(jwt.parseUserId(tampered)).isEmpty();
        // 另一密钥签发
        JwtService other = new JwtService("ffffffffffffffffffffffffffffffff".getBytes(), Duration.ofMinutes(10),
                Clock.fixed(t0, ZoneOffset.UTC));
        assertThat(jwt.parseUserId(other.issue(7L))).isEmpty();
        // 过期
        JwtService later = new JwtService(secret, Duration.ofMinutes(10),
                Clock.fixed(t0.plusSeconds(601), ZoneOffset.UTC));
        assertThat(later.parseUserId(token)).isEmpty();
        // 垃圾输入
        assertThat(jwt.parseUserId("a.b")).isEmpty();
        assertThat(jwt.parseUserId(null)).isEmpty();
        // 弱密钥
        assertThatThrownBy(() -> new JwtService("short".getBytes(), Duration.ofMinutes(1), Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
