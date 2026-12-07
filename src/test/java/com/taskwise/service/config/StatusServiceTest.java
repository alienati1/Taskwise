package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Status;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class StatusServiceTest {

    private static final Operator CONFIG = new Operator(1L);
    private static final Operator OTHER = new Operator(2L);
    private static final long PROJECT = 10L;

    private final StatusRepository repo = mock(StatusRepository.class);
    private final StatusUsageLookup usage = mock(StatusUsageLookup.class);
    private final PermissionChecker permissions = new PermissionChecker(new PermissionDataSource() {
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
            return userId == 1L && projectId == PROJECT ? Set.of(PermissionCode.PROJECT_CONFIG) : Set.of();
        }
    });
    private final StatusService service = new StatusService(repo, usage, permissions);

    private Status todo;
    private Status doing;
    private Status done;
    private List<Status> all;

    private static Status status(long id, String code, String category, boolean initial) {
        Status s = new Status(PROJECT, "STORY", code, code, category, initial, 0);
        ReflectionTestUtils.setField(s, "statusId", id);
        s.setRowVersion(0L);
        return s;
    }

    @BeforeEach
    void setUp() {
        todo = status(1, "TODO", "NOT_STARTED", true);
        doing = status(2, "DOING", "IN_PROGRESS", false);
        done = status(3, "DONE", "DONE", false);
        all = new ArrayList<>(List.of(todo, doing, done));
        when(repo.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(PROJECT, "STORY"))
                .thenReturn(all);
        for (Status s : all) {
            when(repo.findById(s.getStatusId())).thenReturn(Optional.of(s));
        }
        when(repo.saveAndFlush(any(Status.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createRejectsDuplicateCode() {
        when(repo.findByProjectIdAndStatusObjectTypeAndStatusCode(PROJECT, "STORY", "DOING"))
                .thenReturn(Optional.of(doing));
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "STORY", "DOING", "x", "IN_PROGRESS", false, 1))
                .isInstanceOf(DuplicateKeyException.class);
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void createSucceedsAndRejectsSecondInitial() {
        Status created = service.create(CONFIG, PROJECT, "STORY", "REVIEW", "Review", "IN_PROGRESS", false, 5);
        assertThat(created.getStatusCode()).isEqualTo("REVIEW");
        assertThatThrownBy(() -> service.create(CONFIG, PROJECT, "STORY", "NEW2", "n", "NOT_STARTED", true, 1))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void fixedEnumObjectTypesRejected() {
        for (String type : List.of("TASK", "TEST_CASE", "SPRINT", "RELEASE", "TEST_REPORT")) {
            assertThatThrownBy(() -> service.create(CONFIG, PROJECT, type, "A", "a", "DONE", true, 1))
                    .isInstanceOf(ValidationFailedException.class);
        }
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void permissionRequired() {
        assertThatThrownBy(() -> service.create(OTHER, PROJECT, "STORY", "A", "a", "DONE", false, 1))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> service.delete(OTHER, 3L)).isInstanceOf(PermissionDeniedException.class);
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void updateCannotRemoveLastDoneCategory() {
        assertThatThrownBy(() -> service.update(CONFIG, 3L, "Done", "IN_PROGRESS", 0, 0L))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(done.getStatusCategory()).isEqualTo("DONE");
    }

    @Test
    void updateRejectsStaleVersion() {
        assertThatThrownBy(() -> service.update(CONFIG, 2L, "n", "IN_PROGRESS", 0, 9L))
                .isInstanceOf(OptimisticLockConflictException.class);
    }

    @Test
    void deleteUsedStatusRejected() {
        when(usage.countUsage(2L)).thenReturn(3L);
        assertThatThrownBy(() -> service.delete(CONFIG, 2L)).isInstanceOf(ReferentialIntegrityException.class);
        assertThat(doing.isDeletedFlag()).isFalse();
    }

    @Test
    void deleteUnusedNonCriticalStatusMarksDeleted() {
        when(usage.countUsage(2L)).thenReturn(0L);
        service.delete(CONFIG, 2L);
        assertThat(doing.isDeletedFlag()).isTrue();
    }

    @Test
    void deleteInitialOrLastDoneRejected() {
        assertThatThrownBy(() -> service.delete(CONFIG, 1L)).isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> service.delete(CONFIG, 3L)).isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void disableInitialRejected() {
        assertThatThrownBy(() -> service.disable(CONFIG, 1L, 0L, true))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(todo.isStatusEnabledFlag()).isTrue();
    }

    @Test
    void disableUsedRequiresConfirmation() {
        when(usage.countUsage(2L)).thenReturn(4L);
        StatusService.DisableOutcome pending = service.disable(CONFIG, 2L, 0L, false);
        assertThat(pending.applied()).isFalse();
        assertThat(pending.affectedCount()).isEqualTo(4L);
        assertThat(doing.isStatusEnabledFlag()).isTrue();

        StatusService.DisableOutcome applied = service.disable(CONFIG, 2L, 0L, true);
        assertThat(applied.applied()).isTrue();
        assertThat(doing.isStatusEnabledFlag()).isFalse();
    }

    @Test
    void disableLastEnabledDoneRejected() {
        assertThatThrownBy(() -> service.disable(CONFIG, 3L, 0L, true))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void setInitialSwapsFlag() {
        service.setInitial(CONFIG, 2L, 0L);
        assertThat(doing.isStatusInitialFlag()).isTrue();
        assertThat(todo.isStatusInitialFlag()).isFalse();
    }
}
