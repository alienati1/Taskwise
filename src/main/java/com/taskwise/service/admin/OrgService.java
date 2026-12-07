package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Org;
import com.taskwise.repo.DepRepository;
import com.taskwise.repo.OrgRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 组织管理(需求 2.1、2.7、2.8):写操作仅 Admin,ORG_NAME 全系统唯一且区分大小写。 */
@Service
public class OrgService {

    static final int NAME_MAX = 100;

    private final OrgRepository orgs;
    private final DepRepository deps;
    private final PermissionChecker permissions;

    public OrgService(OrgRepository orgs, DepRepository deps, PermissionChecker permissions) {
        this.orgs = orgs;
        this.deps = deps;
        this.permissions = permissions;
    }

    @Transactional
    public Org create(Operator operator, String orgName) {
        permissions.requireOrgAdmin(operator);
        validateName(orgName);
        ensureUnique(orgName, null);
        return save(new Org(orgName), orgName);
    }

    @Transactional
    public Org update(Operator operator, Long orgId, String orgName, Long rowVersion) {
        permissions.requireOrgAdmin(operator);
        Org org = get(orgId);
        VersionCheck.require(org, rowVersion);
        validateName(orgName);
        ensureUnique(orgName, orgId);
        org.setOrgName(orgName);
        return save(org, orgName);
    }

    @Transactional
    public void delete(Operator operator, Long orgId) {
        permissions.requireOrgAdmin(operator);
        Org org = get(orgId);
        if (deps.existsByOrgId(orgId)) {
            throw new ReferentialIntegrityException("组织下仍有部门,不能删除", "orgId");
        }
        org.markDeleted();
        save(org, org.getOrgName());
    }

    @Transactional(readOnly = true)
    public Org get(Long orgId) {
        return orgs.findById(orgId)
                .orElseThrow(() -> new ReferentialIntegrityException("组织不存在", "orgId"));
    }

    @Transactional(readOnly = true)
    public List<Org> list() {
        return orgs.findAll();
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationFailedException("ORG_NAME 不能为空", "orgName");
        }
        if (name.length() > NAME_MAX) {
            throw new ValidationFailedException("ORG_NAME 超过 " + NAME_MAX + " 个字符", "orgName");
        }
    }

    private void ensureUnique(String name, Long selfId) {
        orgs.findByOrgName(name)
                .filter(o -> !o.getOrgId().equals(selfId))
                .ifPresent(o -> {
                    throw new DuplicateKeyException("ORG_NAME 重复: " + name, "orgName", name);
                });
    }

    private Org save(Org org, String nameForError) {
        try {
            return orgs.saveAndFlush(org);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateKeyException("ORG_NAME 重复: " + nameForError, "orgName", nameForError);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }
}
