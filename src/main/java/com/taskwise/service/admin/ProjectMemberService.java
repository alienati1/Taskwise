package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Project;
import com.taskwise.domain.ProjectMember;
import com.taskwise.domain.ProjectRole;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 项目成员角色授予(需求 3.3、3.4):(PROJECT_ID, USER_ID) 唯一,所授角色须与项目同组织。
 * 移出成员(含转交校验)由任务 9.29 实现,不在此处。
 */
@Service
public class ProjectMemberService {

    private final ProjectMemberRepository members;
    private final ProjectRepository projects;
    private final ProjectRoleRepository roles;
    private final UserRepository users;
    private final PermissionChecker permissions;

    public ProjectMemberService(ProjectMemberRepository members, ProjectRepository projects,
            ProjectRoleRepository roles, UserRepository users, PermissionChecker permissions) {
        this.members = members;
        this.projects = projects;
        this.roles = roles;
        this.users = users;
        this.permissions = permissions;
    }

    @Transactional
    public ProjectMember grant(Operator operator, Long projectId, Long userId, Long roleId) {
        permissions.requireOrgAdmin(operator);
        Project project = requireProject(projectId);
        if (userId == null || !users.existsById(userId)) {
            throw new ReferentialIntegrityException("用户不存在", "userId");
        }
        requireSameOrgRole(project, roleId);
        if (members.findByProjectIdAndUserId(projectId, userId).isPresent()) {
            throw duplicate(projectId, userId);
        }
        try {
            return members.saveAndFlush(new ProjectMember(projectId, userId, roleId));
        } catch (DataIntegrityViolationException e) {
            throw duplicate(projectId, userId);
        }
    }

    /** 变更成员角色:新角色同样须与项目同组织。 */
    @Transactional
    public ProjectMember changeRole(Operator operator, Long projectId, Long userId, Long roleId, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        Project project = requireProject(projectId);
        ProjectMember member = members.findByProjectIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ReferentialIntegrityException("项目成员不存在", "userId"));
        VersionCheck.require(member, rowVersion);
        requireSameOrgRole(project, roleId);
        member.setRoleId(roleId);
        try {
            return members.saveAndFlush(member);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectMember> list(Long projectId) {
        return members.findByProjectId(projectId);
    }

    private Project requireProject(Long projectId) {
        if (projectId == null) {
            throw new ReferentialIntegrityException("项目不存在", "projectId");
        }
        return projects.findById(projectId)
                .orElseThrow(() -> new ReferentialIntegrityException("项目不存在", "projectId"));
    }

    private void requireSameOrgRole(Project project, Long roleId) {
        if (roleId == null) {
            throw new ReferentialIntegrityException("角色不存在", "roleId");
        }
        ProjectRole role = roles.findById(roleId)
                .orElseThrow(() -> new ReferentialIntegrityException("角色不存在", "roleId"));
        if (!role.getOrgId().equals(project.getOrgId())) {
            throw new ValidationFailedException("所授角色与项目不属于同一组织", "roleId");
        }
    }

    private DuplicateKeyException duplicate(Long projectId, Long userId) {
        return new DuplicateKeyException("用户已是该项目成员(PROJECT_ID, USER_ID 重复)",
                "userId", userId);
    }
}
