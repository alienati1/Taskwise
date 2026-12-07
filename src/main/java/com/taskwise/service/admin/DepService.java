package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Dep;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.OrgRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 部门管理(需求 2.1、2.7、2.8):写操作仅 Admin,同一组织内 DEP_NAME 唯一且区分大小写。 */
@Service
public class DepService {

    private final DepRepository deps;
    private final OrgRepository orgs;
    private final UserRepository users;
    private final PermissionChecker permissions;

    public DepService(DepRepository deps, OrgRepository orgs, UserRepository users,
            PermissionChecker permissions) {
        this.deps = deps;
        this.orgs = orgs;
        this.users = users;
        this.permissions = permissions;
    }

    @Transactional
    public Dep create(Operator operator, Long orgId, String depName) {
        permissions.requireOrgAdmin(operator);
        validateName(depName);
        if (orgId == null || !orgs.existsById(orgId)) {
            throw new ReferentialIntegrityException("组织不存在", "orgId");
        }
        ensureUnique(orgId, depName, null);
        return save(new Dep(depName, orgId), depName);
    }

    /** 仅修改名称,部门所属组织不可变更。 */
    @Transactional
    public Dep update(Operator operator, Long depId, String depName, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        Dep dep = get(depId);
        VersionCheck.require(dep, rowVersion);
        validateName(depName);
        ensureUnique(dep.getOrgId(), depName, depId);
        dep.setDepName(depName);
        return save(dep, depName);
    }

    @Transactional
    public void delete(Operator operator, Long depId) {
        permissions.requireOrgAdmin(operator);
        Dep dep = get(depId);
        if (users.existsByDepId(depId)) {
            throw new ReferentialIntegrityException("部门下仍有用户,不能删除", "depId");
        }
        dep.markDeleted();
        save(dep, dep.getDepName());
    }

    @Transactional(readOnly = true)
    public Dep get(Long depId) {
        return deps.findById(depId)
                .orElseThrow(() -> new ReferentialIntegrityException("部门不存在", "depId"));
    }

    @Transactional(readOnly = true)
    public List<Dep> list(Long orgId) {
        return orgId == null ? deps.findAll() : deps.findByOrgId(orgId);
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("DEP_NAME 不能为空", "depName");
        }
        if (name.length() > OrgService.NAME_MAX) {
            throw new ValidationFailedException("DEP_NAME 超过 " + OrgService.NAME_MAX + " 个字符", "depName");
        }
    }

    private void ensureUnique(Long orgId, String name, Long selfId) {
        deps.findByOrgIdAndDepName(orgId, name)
                .filter(d -> !d.getDepId().equals(selfId))
                .ifPresent(d -> {
                    throw new DuplicateKeyException("同一组织内 DEP_NAME 重复: " + name, "depName", name);
                });
    }

    private Dep save(Dep dep, String nameForError) {
        try {
            return deps.saveAndFlush(dep);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("同一组织内 DEP_NAME 重复: " + nameForError, "depName", nameForError);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }
}
