package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.AuthenticationFailedException;
import com.taskwise.domain.Raci;
import com.taskwise.domain.User;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.AuthService;
import com.taskwise.security.JwtService;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 属性测试:停用用户的登录、通知与历史保留(Property 7)。
 *
 * <p>当前可测部分:登录拒绝且不签发令牌(需求 2.4)、停用只改启用标志而不触碰历史与 RACI(需求 2.6)。
 * 通知接收人排除(需求 2.5、26.11)依赖 Notification_Engine(任务 15.6),见 {@link NotificationRecipientTodo}。
 */
class DisabledUserPropertyTest {

    private static final Operator ADMIN = new Operator(1L);

    private final UserRepository users = mock(UserRepository.class);
    private final DepRepository deps = mock(DepRepository.class);
    private final RaciRepository raciRepo = mock(RaciRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final JwtService jwt = mock(JwtService.class);
    private final AuthService auth = new AuthService(users, encoder, jwt);
    private final PermissionChecker permissions = new PermissionChecker(new PermissionDataSource() {
        @Override
        public boolean isActiveUser(long userId) {
            return true;
        }

        @Override
        public boolean isOrgAdmin(long userId) {
            return userId == 1L;
        }

        @Override
        public Set<PermissionCode> projectPermissions(long userId, long projectId) {
            return Set.of();
        }
    });
    private final UserService service = new UserService(users, deps, encoder, permissions);

    @Provide
    Arbitrary<String> passwords() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(8).ofMaxLength(40);
    }

    @Provide
    Arbitrary<String> accounts() {
        return Arbitraries.strings().withCharRange('a', 'z').ofMinLength(3).ofMaxLength(20);
    }

    private User storedUser(long id, String account, String password, boolean enabled, long version) {
        User u = new User("EXTERNAL", account, encoder.encode(password), null);
        u.setUserEnabledFlag(enabled);
        ReflectionTestUtils.setField(u, "userId", id);
        ReflectionTestUtils.setField(u, "rowVersion", version);
        return u;
    }

    // Feature: taskwise-core, Property 7: 停用用户的登录、通知与历史保留
    // **Validates: Requirements 2.4**
    @Property(tries = 30)
    void disabledUserLoginIsRejectedAndNoTokenIssued(
            @ForAll("accounts") String account,
            @ForAll("passwords") String password,
            @ForAll("passwords") String wrongPassword) {
        User disabled = storedUser(5L, account, password, false, 0L);
        when(users.findByUserAccountName(account)).thenReturn(Optional.of(disabled));

        // 密码正确也被拒绝
        assertThatThrownBy(() -> auth.login(account, password))
                .isInstanceOf(AuthenticationFailedException.class);
        // 密码错误同样被拒绝
        assertThatThrownBy(() -> auth.login(account, wrongPassword))
                .isInstanceOf(AuthenticationFailedException.class);

        // 不创建会话:从未签发令牌
        verify(jwt, never()).issue(anyLong());
    }

    // Feature: taskwise-core, Property 7: 停用用户的登录、通知与历史保留
    // **Validates: Requirements 2.4**
    @Property(tries = 20)
    void enabledUserLoginStillSucceeds(
            @ForAll("accounts") String account,
            @ForAll("passwords") String password) {
        JwtService realJwt = new JwtService(new byte[32], Duration.ofMinutes(5), Clock.systemUTC());
        AuthService realAuth = new AuthService(users, encoder, realJwt);
        User enabled = storedUser(6L, account, password, true, 0L);
        when(users.findByUserAccountName(account)).thenReturn(Optional.of(enabled));

        AuthService.LoginResult result = realAuth.login(account, password);

        assertThat(result.userId()).isEqualTo(6L);
        assertThat(realJwt.parseUserId(result.token())).contains(6L);
    }

    // Feature: taskwise-core, Property 7: 停用用户的登录、通知与历史保留
    // **Validates: Requirements 2.6**
    @Property(tries = 30)
    void disablingUserOnlyChangesEnabledFlagAndLeavesRaciUntouched(
            @ForAll("accounts") String account,
            @ForAll("passwords") String password,
            @ForAll("passwords") String wrongPassword) {
        when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
        User stored = storedUser(7L, account, password, true, 3L);
        stored.setUserEmail(account + "@example.com");
        stored.setUserNickname(account);
        String hashBefore = stored.getUserPassword();
        when(users.findById(7L)).thenReturn(Optional.of(stored));

        Raci r1 = new Raci("STORY", 100L, 7L, "RESPONSIBLE", 1L);
        Raci r2 = new Raci("TASK", 200L, 7L, "ACCOUNTABLE", 1L);
        List<Raci> raciBefore = List.of(r1, r2);
        when(raciRepo.findByObjectTypeAndObjectId("STORY", 100L)).thenReturn(raciBefore);

        User result = service.setEnabled(ADMIN, 7L, false, 3L);

        assertThat(result.isUserEnabledFlag()).isFalse();
        // 其余字段不变,记录未被软删除
        assertThat(result.getUserId()).isEqualTo(7L);
        assertThat(result.getUserAccountName()).isEqualTo(account);
        assertThat(result.getUserPassword()).isEqualTo(hashBefore);
        assertThat(result.getUserEmail()).isEqualTo(account + "@example.com");
        assertThat(result.getUserNickname()).isEqualTo(account);
        assertThat(result.isDeletedFlag()).isFalse();

        // 只保存用户本身,不删除用户
        verify(users).saveAndFlush(stored);
        verify(users, never()).delete(any(User.class));
        verify(users, never()).deleteById(any());

        // RACI 记录未被服务触碰,内容保持不变
        verify(raciRepo, never()).delete(any(Raci.class));
        verify(raciRepo, never()).save(any(Raci.class));
        assertThat(raciRepo.findByObjectTypeAndObjectId("STORY", 100L)).containsExactly(r1, r2);
        assertThat(r1.getUserId()).isEqualTo(7L);
        assertThat(r1.getRole()).isEqualTo("RESPONSIBLE");
        assertThat(r2.getUserId()).isEqualTo(7L);
        assertThat(r2.getRole()).isEqualTo("ACCOUNTABLE");
    }

    /**
     * TODO(任务 15.6):Notification_Engine 实现后,在此补充需求 2.5、26.11 的属性测试:
     * 对任意含停用用户的候选接收人集合,最终接收人集合不含停用用户,且不为其生成 Notify_Record。
     * 目前 com.taskwise.engine.notify 仅有 package-info,无可测的接收人过滤逻辑。
     */
    @Disabled("等待 Notification_Engine(任务 15.6)")
    static class NotificationRecipientTodo {
        @Test
        void disabledUsersAreNeverNotificationRecipients() {
            // Feature: taskwise-core, Property 7: 停用用户的登录、通知与历史保留
            // **Validates: Requirements 2.5, 26.11**
        }
    }
}
