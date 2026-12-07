package com.taskwise.security;

import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.RolePermissionRepository;
import com.taskwise.repo.UserRepository;
import java.util.EnumSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaPermissionDataSource implements PermissionDataSource {
    private final UserRepository users;
    private final ProjectMemberRepository members;
    private final ProjectRoleRepository roles;
    private final RolePermissionRepository rolePermissions;

    public JpaPermissionDataSource(UserRepository users, ProjectMemberRepository members,
            ProjectRoleRepository roles, RolePermissionRepository rolePermissions) {
        this.users = users;
        this.members = members;
        this.roles = roles;
        this.rolePermissions = rolePermissions;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActiveUser(long userId) {
        return users.findById(userId).map(u -> u.isUserEnabledFlag()).orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOrgAdmin(long userId) {
        return users.findById(userId).map(u -> u.isUserEnabledFlag() && u.isUserAdminFlag()).orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<PermissionCode> projectPermissions(long userId, long projectId) {
        Set<PermissionCode> result = EnumSet.noneOf(PermissionCode.class);
        if (!isActiveUser(userId)) {
            return result;
        }
        members.findByProjectIdAndUserId(projectId, userId).ifPresent(m -> {
            if (roles.findById(m.getRoleId()).isPresent()) {
                rolePermissions.findByRoleId(m.getRoleId())
                        .forEach(p -> PermissionCode.parse(p.getRolePermissionCode()).ifPresent(result::add));
            }
        });
        return result;
    }
}
