package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.api.UserController;
import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.User;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import com.taskwise.service.admin.UserService.UserCommand;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class UserServiceTest {

    private static final Operator ADMIN = new Operator(1L);
    private static final Operator NORMAL = new Operator(2L);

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

    private static UserCommand cmd(String type, String account, String password, Long depId, Long version) {
        return new UserCommand(type, account, password, null, null, null, null, null, null, false, depId, version);
    }

    private void stubSave() {
        when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void passwordIsStoredAsHashOnly() {
        stubSave();
        when(deps.existsById(10L)).thenReturn(true);

        User u = service.create(ADMIN, cmd("INTERNAL", "alice", "s3cret-pass", 10L, null));

        assertThat(u.getUserPassword()).isNotEqualTo("s3cret-pass");
        assertThat(encoder.matches("s3cret-pass", u.getUserPassword())).isTrue();
    }

    @Test
    void responseDtoHasNoPasswordField() {
        assertThat(Arrays.stream(UserController.UserResponse.class.getRecordComponents())
                .map(c -> c.getName().toLowerCase()))
                .noneMatch(n -> n.contains("password") || n.contains("hash"));
    }

    @Test
    void nonExternalWithoutDepIsRejected() {
        assertThatThrownBy(() -> service.create(ADMIN, cmd("INTERNAL", "bob", "s3cret-pass", null, null)))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("DEP_ID");
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void externalWithoutDepIsAllowed() {
        stubSave();

        User u = service.create(ADMIN, cmd("EXTERNAL", "client", "s3cret-pass", null, null));

        assertThat(u.getDepId()).isNull();
    }

    @Test
    void duplicateAccountNameIsRejectedCaseSensitively() {
        stubSave();
        User existing = new User("EXTERNAL", "Carol", "h", null);
        ReflectionTestUtils.setField(existing, "userId", 7L);
        when(users.findByUserAccountName("Carol")).thenReturn(Optional.of(existing));
        when(users.findByUserAccountName("carol")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(ADMIN, cmd("EXTERNAL", "Carol", "s3cret-pass", null, null)))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(service.create(ADMIN, cmd("EXTERNAL", "carol", "s3cret-pass", null, null))
                .getUserAccountName()).isEqualTo("carol");
    }

    @Test
    void nonAdminCannotCreate() {
        assertThatThrownBy(() -> service.create(NORMAL, cmd("EXTERNAL", "x", "s3cret-pass", null, null)))
                .isInstanceOf(PermissionDeniedException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void updateWithoutPasswordKeepsHashAndClearingDepOnInternalIsRejected() {
        stubSave();
        User stored = new User("INTERNAL", "dave", "old-hash", 10L);
        ReflectionTestUtils.setField(stored, "userId", 3L);
        ReflectionTestUtils.setField(stored, "rowVersion", 1L);
        when(users.findById(3L)).thenReturn(Optional.of(stored));
        when(users.findByUserAccountName("dave")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.update(ADMIN, 3L, cmd("INTERNAL", "dave", null, null, 1L)))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(stored.getDepId()).isEqualTo(10L);

        when(deps.existsById(11L)).thenReturn(true);
        User updated = service.update(ADMIN, 3L, cmd("INTERNAL", "dave", null, 11L, 1L));
        assertThat(updated.getUserPassword()).isEqualTo("old-hash");
        assertThat(updated.getDepId()).isEqualTo(11L);
    }

    @Test
    void disableOnlyClearsEnabledFlagAndDoesNotDelete() {
        stubSave();
        User stored = new User("INTERNAL", "erin", "h", 10L);
        ReflectionTestUtils.setField(stored, "userId", 4L);
        ReflectionTestUtils.setField(stored, "rowVersion", 0L);
        when(users.findById(4L)).thenReturn(Optional.of(stored));

        User u = service.setEnabled(ADMIN, 4L, false, 0L);

        assertThat(u.isUserEnabledFlag()).isFalse();
        assertThat(u.isDeletedFlag()).isFalse();
        assertThat(u.getUserAccountName()).isEqualTo("erin");
        assertThat(u.getDepId()).isEqualTo(10L);
    }
}
