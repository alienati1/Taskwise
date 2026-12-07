package com.taskwise.service.admin;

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
import com.taskwise.domain.Dep;
import com.taskwise.domain.Org;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.OrgRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OrgDepServiceTest {

    private static final Operator ADMIN = new Operator(1L);
    private static final Operator NORMAL = new Operator(2L);

    private final OrgRepository orgs = mock(OrgRepository.class);
    private final DepRepository deps = mock(DepRepository.class);
    private final UserRepository users = mock(UserRepository.class);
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
    private final OrgService orgService = new OrgService(orgs, deps, permissions);
    private final DepService depService = new DepService(deps, orgs, users, permissions);

    private static Org org(long id, String name, long version) {
        Org o = new Org(name);
        ReflectionTestUtils.setField(o, "orgId", id);
        ReflectionTestUtils.setField(o, "rowVersion", version);
        return o;
    }

    private static Dep dep(long id, long orgId, String name, long version) {
        Dep d = new Dep(name, orgId);
        ReflectionTestUtils.setField(d, "depId", id);
        ReflectionTestUtils.setField(d, "rowVersion", version);
        return d;
    }

    @Test
    void orgCreateRejectsDuplicateNameAndSavesNothing() {
        when(orgs.findByOrgName("Acme")).thenReturn(Optional.of(org(9, "Acme", 0)));

        assertThatThrownBy(() -> orgService.create(ADMIN, "Acme"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("ORG_NAME");
        verify(orgs, never()).saveAndFlush(any());
    }

    @Test
    void orgNameComparisonIsCaseSensitive() {
        when(orgs.findByOrgName("acme")).thenReturn(Optional.empty());
        when(orgs.saveAndFlush(any(Org.class))).thenAnswer(i -> i.getArgument(0));

        Org created = orgService.create(ADMIN, "acme");

        assertThat(created.getOrgName()).isEqualTo("acme");
    }

    @Test
    void nonAdminCannotWrite() {
        assertThatThrownBy(() -> orgService.create(NORMAL, "X")).isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> depService.create(NORMAL, 1L, "X")).isInstanceOf(PermissionDeniedException.class);
        verify(orgs, never()).saveAndFlush(any());
        verify(deps, never()).saveAndFlush(any());
    }

    @Test
    void orgUpdateWithStaleVersionIsRejectedAndEntityUnchanged() {
        Org stored = org(1, "Old", 3);
        when(orgs.findById(1L)).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> orgService.update(ADMIN, 1L, "New", 2L))
                .isInstanceOf(OptimisticLockConflictException.class);
        assertThat(stored.getOrgName()).isEqualTo("Old");
        verify(orgs, never()).saveAndFlush(any());
    }

    @Test
    void orgUpdateKeepingOwnNameIsNotADuplicate() {
        Org stored = org(1, "Same", 0);
        when(orgs.findById(1L)).thenReturn(Optional.of(stored));
        when(orgs.findByOrgName("Same")).thenReturn(Optional.of(stored));
        when(orgs.saveAndFlush(any(Org.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(orgService.update(ADMIN, 1L, "Same", 0L).getOrgName()).isEqualTo("Same");
    }

    @Test
    void orgWithDepartmentsCannotBeDeleted() {
        when(orgs.findById(1L)).thenReturn(Optional.of(org(1, "A", 0)));
        when(deps.existsByOrgId(1L)).thenReturn(true);

        assertThatThrownBy(() -> orgService.delete(ADMIN, 1L)).isInstanceOf(ReferentialIntegrityException.class);
        verify(orgs, never()).saveAndFlush(any());
    }

    @Test
    void depNameUniqueWithinOrgOnly() {
        when(orgs.existsById(1L)).thenReturn(true);
        when(orgs.existsById(2L)).thenReturn(true);
        when(deps.findByOrgIdAndDepName(1L, "R&D")).thenReturn(Optional.of(dep(5, 1, "R&D", 0)));
        when(deps.findByOrgIdAndDepName(2L, "R&D")).thenReturn(Optional.empty());
        when(deps.saveAndFlush(any(Dep.class))).thenAnswer(i -> i.getArgument(0));

        assertThatThrownBy(() -> depService.create(ADMIN, 1L, "R&D")).isInstanceOf(DuplicateKeyException.class);
        assertThat(depService.create(ADMIN, 2L, "R&D").getOrgId()).isEqualTo(2L);
    }

    @Test
    void depWithUsersCannotBeDeleted() {
        when(deps.findById(5L)).thenReturn(Optional.of(dep(5, 1, "R&D", 0)));
        when(users.existsByDepId(5L)).thenReturn(true);

        assertThatThrownBy(() -> depService.delete(ADMIN, 5L)).isInstanceOf(ReferentialIntegrityException.class);
        verify(deps, never()).saveAndFlush(any());
    }
}
