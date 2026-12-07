package com.taskwise.service.raci;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.ProjectMember;
import com.taskwise.domain.Raci;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import com.taskwise.service.raci.RaciObjectLookup.UnfinishedAssignment;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class RaciServiceTest {

    private static final Operator EDITOR = new Operator(1L);
    private static final Operator VIEWER = new Operator(2L);
    private static final long PROJECT = 10L;
    private static final long OBJECT = 100L;

    private final RaciRepository raci = mock(RaciRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final RaciObjectLookup objects = mock(RaciObjectLookup.class);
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
            return userId == 1L ? Set.of(PermissionCode.PROJECT_EDIT, PermissionCode.PROJECT_VIEW)
                    : Set.of(PermissionCode.PROJECT_VIEW);
        }
    });
    private final RaciService service = new RaciService(raci, members, objects, permissions);

    @BeforeEach
    void setUp() {
        when(objects.projectIdOf(DomainObjectType.TASK, OBJECT)).thenReturn(Optional.of(PROJECT));
        when(members.findByProjectIdAndUserId(PROJECT, 7L))
                .thenReturn(Optional.of(new ProjectMember(PROJECT, 7L, 1L)));
        when(members.findByProjectIdAndUserId(PROJECT, 8L))
                .thenReturn(Optional.of(new ProjectMember(PROJECT, 8L, 1L)));
        when(raci.saveAndFlush(any(Raci.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Raci existing(long userId, String role) {
        return new Raci("TASK", OBJECT, userId, role, PROJECT);
    }

    @Test
    void assignCreatesRecordWithObjectProject() {
        Raci r = service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "RESPONSIBLE");
        assertThat(r.getProjectId()).isEqualTo(PROJECT);
        assertThat(r.getUserId()).isEqualTo(7L);
        assertThat(r.getRole()).isEqualTo("RESPONSIBLE");
    }

    @Test
    void sameUserMayHoldSeveralRoles() {
        when(raci.findByObjectTypeAndObjectIdAndUserIdAndRole("TASK", OBJECT, 7L, "ACCOUNTABLE"))
                .thenReturn(Optional.empty());
        when(raci.findByObjectTypeAndObjectIdAndRole("TASK", OBJECT, "ACCOUNTABLE")).thenReturn(List.of());
        Raci r = service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "ACCOUNTABLE");
        assertThat(r.getRole()).isEqualTo("ACCOUNTABLE");
    }

    @Test
    void duplicateAssignmentRejected() {
        when(raci.findByObjectTypeAndObjectIdAndUserIdAndRole("TASK", OBJECT, 7L, "RESPONSIBLE"))
                .thenReturn(Optional.of(existing(7L, "RESPONSIBLE")));
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "RESPONSIBLE"))
                .isInstanceOf(DuplicateKeyException.class).hasMessage("记录已存在");
        verify(raci, never()).saveAndFlush(any());
    }

    @Test
    void secondAccountableRejected() {
        when(raci.findByObjectTypeAndObjectIdAndRole("TASK", OBJECT, "ACCOUNTABLE"))
                .thenReturn(List.of(existing(8L, "ACCOUNTABLE")));
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "ACCOUNTABLE"))
                .isInstanceOf(ValidationFailedException.class).hasMessage("每个对象最多一个 ACCOUNTABLE");
        verify(raci, never()).saveAndFlush(any());
    }

    @Test
    void nonMemberRejected() {
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", OBJECT, 99L, "INFORMED"))
                .isInstanceOf(ValidationFailedException.class).hasMessage("用户不属于该项目");
        verify(raci, never()).saveAndFlush(any());
    }

    @Test
    void projectMismatchRejected() {
        when(objects.projectIdOf(DomainObjectType.TASK, OBJECT)).thenReturn(Optional.of(11L));
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "INFORMED"))
                .isInstanceOf(ValidationFailedException.class).hasMessage("项目不一致");
        verify(raci, never()).saveAndFlush(any());
    }

    @Test
    void missingObjectRejected() {
        when(objects.projectIdOf(DomainObjectType.TASK, 5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", 5L, 7L, "INFORMED"))
                .isInstanceOf(ReferentialIntegrityException.class);
    }

    @Test
    void invalidRoleAndTypeRejected() {
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "TASK", OBJECT, 7L, "BOSS"))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> service.assign(EDITOR, PROJECT, "NOTE", OBJECT, 7L, "INFORMED"))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void assignRequiresProjectEdit() {
        assertThatThrownBy(() -> service.assign(VIEWER, PROJECT, "TASK", OBJECT, 7L, "INFORMED"))
                .isInstanceOf(PermissionDeniedException.class);
        verify(raci, never()).saveAndFlush(any());
    }

    @Test
    void transferReplacesUserAndFlushesDeleteFirst() {
        Raci old = existing(7L, "ACCOUNTABLE");
        when(raci.findByObjectTypeAndObjectIdAndUserIdAndRole("TASK", OBJECT, 7L, "ACCOUNTABLE"))
                .thenReturn(Optional.of(old));
        when(raci.findByObjectTypeAndObjectIdAndUserIdAndRole("TASK", OBJECT, 8L, "ACCOUNTABLE"))
                .thenReturn(Optional.empty());
        when(raci.findByObjectTypeAndObjectIdAndRole("TASK", OBJECT, "ACCOUNTABLE")).thenReturn(List.of());

        Raci created = service.transfer(EDITOR, PROJECT, "TASK", OBJECT, "ACCOUNTABLE", 7L, 8L);

        assertThat(created.getUserId()).isEqualTo(8L);
        InOrder order = inOrder(raci);
        order.verify(raci).softDelete(old);
        order.verify(raci).flush();
        order.verify(raci).saveAndFlush(any(Raci.class));
    }

    @Test
    void transferRejectsNonMemberTargetAndMissingSource() {
        when(raci.findByObjectTypeAndObjectIdAndUserIdAndRole("TASK", OBJECT, 7L, "RESPONSIBLE"))
                .thenReturn(Optional.of(existing(7L, "RESPONSIBLE")));
        assertThatThrownBy(() -> service.transfer(EDITOR, PROJECT, "TASK", OBJECT, "RESPONSIBLE", 7L, 99L))
                .isInstanceOf(ValidationFailedException.class).hasMessage("用户不属于该项目");
        assertThatThrownBy(() -> service.transfer(EDITOR, PROJECT, "TASK", OBJECT, "RESPONSIBLE", 8L, 7L))
                .isInstanceOf(ReferentialIntegrityException.class);
        assertThatThrownBy(() -> service.transfer(EDITOR, PROJECT, "TASK", OBJECT, "INFORMED", 7L, 8L))
                .isInstanceOf(ValidationFailedException.class);
        verify(raci, never()).softDelete(any());
    }

    @Test
    void unfinishedAssignmentsDelegatesToLookup() {
        List<UnfinishedAssignment> expected = List.of(new UnfinishedAssignment("TASK", OBJECT, "RESPONSIBLE"));
        when(objects.findUnfinishedAssignments(PROJECT, 7L)).thenReturn(expected);
        assertThat(service.unfinishedAssignments(PROJECT, 7L)).isEqualTo(expected);
        assertThat(service.listUnfinished(VIEWER, PROJECT, 7L)).isEqualTo(expected);
    }
}
