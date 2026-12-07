package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.ProjectRole;
import com.taskwise.domain.RolePermission;
import com.taskwise.repo.OrgRepository;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.RolePermissionRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 项目角色与权限点配置(需求 3.1、3.2、3.3)。
 * 写操作仅 Admin;同一组织内 ROLE_NAME 唯一;权限点仅限 7 个固定码值,(ROLE_ID, 码值) 唯一。
 */
@Service
public class ProjectRoleService {

    private final ProjectRoleRepository roles;
    private final RolePermissionRepository rolePermissions;
    private final ProjectMemberRepository members;
    private final OrgRepository orgs;
    private final PermissionChecker permissions;

    public ProjectRoleService(ProjectRoleRepository roles, RolePermissionRepository rolePermissions,
            ProjectMemberRepository members, OrgRepository orgs, PermissionChecker permissions) {
        this.roles = roles;
        this.rolePermissions = rolePermissions;
        this.members = members;
        this.orgs = orgs;
        this.permissions = permissions;
    }

    @Transactional
    public ProjectRole create(Operator operator, Long orgId, String roleName) {
        permissions.requireOrgAdmin(operator);
        validateName(roleName);
        if (orgId == null || !orgs.existsById(orgId)) {
            throw new ReferentialIntegrityException("组织不存在", "orgId");
        }
        ensureUnique(orgId, roleName, null);
        return saveRole(new ProjectRole(roleName, orgId), roleName);
    }

    /** 仅修改名称,角色所属组织不可变更。 */
    @Transactional
    public ProjectRole rename(Operator operator, Long roleId, String roleName, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        ProjectRole role = get(roleId);
        VersionCheck.require(role, rowVersion);
        validateName(roleName);
        ensureUnique(role.getOrgId(), roleName, roleId);
        role.setRoleName(roleName);
        return saveRole(role, roleName);
    }

    /** 角色仍授予给项目成员时不能删除;删除时一并逻辑删除其权限点。 */
    @Transactional
    public void delete(Operator operator, Long roleId) {
        permissions.requireOrgAdmin(operator);
        ProjectRole role = get(roleId);
        if (members.existsByRoleId(roleId)) {
            throw new ReferentialIntegrityException("角色已授予项目成员,不能删除", "roleId");
        }
        for (RolePermission rp : rolePermissions.findByRoleId(roleId)) {
            rolePermissions.softDelete(rp);
        }
        role.markDeleted();
        saveRole(role, role.getRoleName());
    }

    /** 为角色添加一个权限点。码值不在 7 个固定权限点内或已存在均拒绝。 */
    @Transactional
    public RolePermission addPermission(Operator operator, Long roleId, String code) {
        permissions.requireOrgAdmin(operator);
        get(roleId);
        if (PermissionCode.parse(code).isEmpty()) {
            throw new ValidationFailedException("权限点不在 7 个固定权限点内: " + code, "rolePermissionCode");
        }
        if (rolePermissions.findByRoleIdAndRolePermissionCode(roleId, code).isPresent()) {
            throw new DuplicateKeyException("角色已包含该权限点: " + code, "rolePermissionCode", code);
        }
        try {
            return rolePermissions.saveAndFlush(new RolePermission(roleId, code));
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("角色已包含该权限点: " + code, "rolePermissionCode", code);
        }
    }

    @Transactional
    public void removePermission(Operator operator, Long roleId, String code) {
        permissions.requireOrgAdmin(operator);
        get(roleId);
        RolePermission rp = rolePermissions.findByRoleIdAndRolePermissionCode(roleId, code)
                .orElseThrow(() -> new ReferentialIntegrityException("角色不包含该权限点", "rolePermissionCode"));
        rolePermissions.softDelete(rp);
    }

    @Transactional(readOnly = true)
    public ProjectRole get(Long roleId) {
        return roles.findById(roleId)
                .orElseThrow(() -> new ReferentialIntegrityException("角色不存在", "roleId"));
    }

    @Transactional(readOnly = true)
    public List<ProjectRole> list(Long orgId) {
        return orgId == null ? roles.findAll() : roles.findByOrgId(orgId);
    }

    @Transactional(readOnly = true)
    public List<RolePermission> listPermissions(Long roleId) {
        get(roleId);
        return rolePermissions.findByRoleId(roleId);
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("ROLE_NAME 不能为空", "roleName");
        }
        if (name.length() > OrgService.NAME_MAX) {
            throw new ValidationFailedException("ROLE_NAME 超过 " + OrgService.NAME_MAX + " 个字符", "roleName");
        }
    }

    private void ensureUnique(Long orgId, String name, Long selfId) {
        roles.findByOrgIdAndRoleName(orgId, name)
                .filter(r -> !r.getRoleId().equals(selfId))
                .ifPresent(r -> {
                    throw new DuplicateKeyException("同一组织内 ROLE_NAME 重复: " + name, "roleName", name);
                });
    }

    private ProjectRole saveRole(ProjectRole role, String nameForError) {
        try {
            return roles.saveAndFlush(role);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("同一组织内 ROLE_NAME 重复: " + nameForError, "roleName", nameForError);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }
}
