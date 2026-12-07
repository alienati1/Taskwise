package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Project;
import com.taskwise.domain.ProjectMember;
import com.taskwise.domain.ProjectRole;
import com.taskwise.domain.RolePermission;
import com.taskwise.repo.OrgRepository;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.RolePermissionRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ProjectRoleMemberServiceTest {

    private static final Operator ADMIN = new Operator(1L);
    private static final Operator NORMAL = new Operator(2L);

    private final ProjectRoleRepository roles = mock(ProjectRoleRepository.class);
    private final RolePermissionRepository rolePermissions = mock(RolePermissionRepository.class);
    private final ProjectMemberRepository members = mock(ProjectMemberRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final OrgRepository orgs = mock(OrgRepository.class);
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
    private final ProjectRoleService roleService =
            new ProjectRoleService(roles, rolePermissions, members, orgs, permissions);
    private final ProjectMemberService memberService =
            new ProjectMemberService(members, projects, roles, users, permissions);

    private static ProjectRole role(long id, long orgId) {
        ProjectRole r = new ProjectRole("dev", orgId);
        ReflectionTestUtils.setField(r, "roleId", id);
        return r;
    }

    private static Project project(long id, long orgId) {
        Project p = new Project("p", orgId);
        ReflectionTestUtils.setField(p, "projectId", id);
        return p;
    }

    @Test
    void allSevenPermissionCodesAreAccepted() {
        when(roles.findById(5L)).thenReturn(Optional.of(role(5L, 1L)));
        when(rolePermissions.findByRoleIdAndRolePermissionCode(any(), any())).thenReturn(Optional.empty());
        when(rolePermissions.saveAndFlush(any(RolePermission.class))).thenAnswer(i -> i.getArgument(0));

        for (PermissionCode code : PermissionCode.values()) {
            assertThat(roleService.addPermission(ADMIN, 5L, code.name()).getRolePermissionCode())
                    .isEqualTo(code.name());
        }
        assertThat(PermissionCode.values()).hasSize(7);
    }

    @Test
    void unknownPermissionCodeIsRejected() {
        when(roles.findById(5L)).thenReturn(Optional.of(role(5L, 1L)));

        assertThatThrownBy(() -> roleService.addPermission(ADMIN, 5L, "PROJECT_FLY"))
                .isInstanceOf(ValidationFailedException.class);
        verify(rolePermissions, never()).saveAndFlush(any());
    }

    @Test
    void duplicateRolePermissionIsRejected() {
        when(roles.findById(5L)).thenReturn(Optional.of(role(5L, 1L)));
        when(rolePermissions.findByRoleIdAndRolePermissionCode(5L, "LOG_VIEW"))
                .thenReturn(Optional.of(new RolePermission(5L, "LOG_VIEW")));

        assertThatThrownBy(() -> roleService.addPermission(ADMIN, 5L, "LOG_VIEW"))
                .isInstanceOf(DuplicateKeyException.class);
        verify(rolePermissions, never()).saveAndFlush(any());
    }

    @Test
    void duplicateRoleNameInSameOrgIsRejected() {
        when(orgs.existsById(1L)).thenReturn(true);
        when(roles.findByOrgIdAndRoleName(1L, "dev")).thenReturn(Optional.of(role(9L, 1L)));

        assertThatThrownBy(() -> roleService.create(ADMIN, 1L, "dev"))
                .isInstanceOf(DuplicateKeyException.class);
        verify(roles, never()).saveAndFlush(any());
    }

    @Test
    void nonAdminCannotManageRoles() {
        assertThatThrownBy(() -> roleService.create(NORMAL, 1L, "dev"))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> memberService.grant(NORMAL, 1L, 2L, 3L))
                .isInstanceOf(PermissionDeniedException.class);
        verify(roles, never()).saveAndFlush(any());
        verify(members, never()).saveAndFlush(any());
    }

    @Test
    void grantRejectsDuplicateMember() {
        when(projects.findById(1L)).thenReturn(Optional.of(project(1L, 1L)));
        when(users.existsById(2L)).thenReturn(true);
        when(roles.findById(3L)).thenReturn(Optional.of(role(3L, 1L)));
        when(members.findByProjectIdAndUserId(1L, 2L))
                .thenReturn(Optional.of(new ProjectMember(1L, 2L, 3L)));

        assertThatThrownBy(() -> memberService.grant(ADMIN, 1L, 2L, 3L))
                .isInstanceOf(DuplicateKeyException.class);
        verify(members, never()).saveAndFlush(any());
    }

    @Test
    void grantRejectsRoleFromAnotherOrg() {
        when(projects.findById(1L)).thenReturn(Optional.of(project(1L, 1L)));
        when(users.existsById(2L)).thenReturn(true);
        when(roles.findById(3L)).thenReturn(Optional.of(role(3L, 99L)));

        assertThatThrownBy(() -> memberService.grant(ADMIN, 1L, 2L, 3L))
                .isInstanceOf(ValidationFailedException.class);
        verify(members, never()).saveAndFlush(any());
    }

    @Test
    void grantSucceedsForSameOrgRole() {
        when(projects.findById(1L)).thenReturn(Optional.of(project(1L, 1L)));
        when(users.existsById(2L)).thenReturn(true);
        when(roles.findById(3L)).thenReturn(Optional.of(role(3L, 1L)));
        when(members.findByProjectIdAndUserId(1L, 2L)).thenReturn(Optional.empty());
        when(members.saveAndFlush(any(ProjectMember.class))).thenAnswer(i -> i.getArgument(0));

        ProjectMember m = memberService.grant(ADMIN, 1L, 2L, 3L);

        assertThat(m.getProjectId()).isEqualTo(1L);
        assertThat(m.getUserId()).isEqualTo(2L);
        assertThat(m.getRoleId()).isEqualTo(3L);
    }
}
