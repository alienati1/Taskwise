package com.taskwise.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskwise.domain.User;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import com.taskwise.service.admin.UserService;
import com.taskwise.service.admin.UserService.UserCommand;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 属性测试:用户密码只存哈希且从不回显。
 *
 * <p>位于 com.taskwise.api 包,以便访问 UserResponse.of(User)(包内可见)。
 */
class UserPasswordPropertyTest {

    private static final Operator ADMIN = new Operator(1L);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final UserRepository users = mock(UserRepository.class);
    private final DepRepository deps = mock(DepRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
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
        // 固定前缀 "Pw!" 保证明文不会偶然作为 JSON 键名或账号名的子串出现;bcrypt 上限 72 字节
        return Arbitraries.strings().alpha().numeric().ofMinLength(8).ofMaxLength(40).map(s -> "Pw!" + s);
    }

    @Provide
    Arbitrary<String> accounts() {
        return Arbitraries.strings().withCharRange('a', 'z').ofMinLength(3).ofMaxLength(20);
    }

    // Feature: taskwise-core, Property 6: 密码只存哈希且从不回显
    // **Validates: Requirements 2.2**
    @Property(tries = 50)
    void passwordIsStoredAsHashAndNeverEchoed(
            @ForAll("passwords") String password,
            @ForAll("accounts") String account) throws Exception {
        when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User created = service.create(ADMIN, new UserCommand("EXTERNAL", account, password,
                null, null, null, null, null, null, false, null, null));

        // 只存哈希:存储值不是明文,且能被编码器校验
        String hash = created.getUserPassword();
        assertThat(hash).isNotEqualTo(password);
        assertThat(hash).doesNotContain(password);
        assertThat(encoder.matches(password, hash)).isTrue();

        // 响应 DTO 序列化后既不含明文也不含哈希
        String json = MAPPER.writeValueAsString(UserController.UserResponse.of(created));
        assertThat(json).doesNotContain(password);
        assertThat(json).doesNotContain(hash);
        assertThat(json.toLowerCase()).doesNotContain("password").doesNotContain("hash");
    }
}
