package com.taskwise.service.raci;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.DomainObjectType;
import com.taskwise.domain.Raci;
import com.taskwise.repo.ProjectMemberRepository;
import com.taskwise.repo.RaciRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.service.raci.RaciObjectLookup.UnfinishedAssignment;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RACI 责任分配(需求 14.1-14.5、14.7):四元组唯一、每对象最多一个 ACCOUNTABLE、
 * 用户须为对象所属项目成员、RACI 的 PROJECT_ID 须与对象所属项目一致。
 */
@Service
public class RaciService {

    public static final String RESPONSIBLE = "RESPONSIBLE";
    public static final String ACCOUNTABLE = "ACCOUNTABLE";
    static final Set<String> ROLES = Set.of(RESPONSIBLE, ACCOUNTABLE, "CONSULTED", "INFORMED");
    static final Set<String> TRANSFERABLE_ROLES = Set.of(RESPONSIBLE, ACCOUNTABLE);

    static final String MSG_DUPLICATE = "记录已存在";
    static final String MSG_ONE_ACCOUNTABLE = "每个对象最多一个 ACCOUNTABLE";
    static final String MSG_NOT_MEMBER = "用户不属于该项目";
    static final String MSG_PROJECT_MISMATCH = "项目不一致";

    private final RaciRepository raci;
    private final ProjectMemberRepository members;
    private final RaciObjectLookup objects;
    private final PermissionChecker permissions;

    public RaciService(RaciRepository raci, ProjectMemberRepository members, RaciObjectLookup objects,
            PermissionChecker permissions) {
        this.raci = raci;
        this.members = members;
        this.objects = objects;
        this.permissions = permissions;
    }

    @Transactional
    public Raci assign(Operator operator, Long projectId, String objectType, Long objectId, Long userId,
            String role) {
        permissions.requireProjectPermission(operator, requireId(projectId, "projectId"),
                PermissionCode.PROJECT_EDIT);
        DomainObjectType type = parseType(objectType);
        requireRole(role, ROLES);
        requireId(userId, "userId");
        requireObjectInProject(type, objectId, projectId);
        requireMember(projectId, userId);
        return insert(type, objectId, userId, role, projectId);
    }

    /** 软删除一条 RACI 记录;记录须属于路径中的项目。 */
    @Transactional
    public void remove(Operator operator, Long projectId, Long raciId) {
        permissions.requireProjectPermission(operator, requireId(projectId, "projectId"),
                PermissionCode.PROJECT_EDIT);
        Raci record = raci.findById(requireId(raciId, "raciId"))
                .filter(r -> projectId.equals(r.getProjectId()))
                .orElseThrow(() -> new ReferentialIntegrityException("RACI 记录不存在", "raciId"));
        raci.softDelete(record);
    }

    /**
     * 转交:把对象上 fromUser 的 RESPONSIBLE/ACCOUNTABLE 记录替换为 toUser。
     * 新用户须为项目成员,且不得已持有同一角色。
     */
    @Transactional
    public Raci transfer(Operator operator, Long projectId, String objectType, Long objectId, String role,
            Long fromUserId, Long toUserId) {
        permissions.requireProjectPermission(operator, requireId(projectId, "projectId"),
                PermissionCode.PROJECT_EDIT);
        DomainObjectType type = parseType(objectType);
        requireRole(role, TRANSFERABLE_ROLES);
        requireId(fromUserId, "fromUserId");
        requireId(toUserId, "toUserId");
        requireObjectInProject(type, objectId, projectId);
        Raci old = raci.findByObjectTypeAndObjectIdAndUserIdAndRole(type.name(), objectId, fromUserId, role)
                .orElseThrow(() -> new ReferentialIntegrityException("原责任人记录不存在", "fromUserId"));
        requireMember(projectId, toUserId);
        if (raci.findByObjectTypeAndObjectIdAndUserIdAndRole(type.name(), objectId, toUserId, role)
                .isPresent()) {
            throw duplicate(toUserId);
        }
        raci.softDelete(old);
        raci.flush(); // 先落库删除,避免与 ACCOUNTABLE 唯一索引冲突
        return insert(type, objectId, toUserId, role, projectId);
    }

    @Transactional(readOnly = true)
    public List<Raci> list(Operator operator, Long projectId, String objectType, Long objectId) {
        permissions.requireProjectPermission(operator, requireId(projectId, "projectId"),
                PermissionCode.PROJECT_VIEW);
        DomainObjectType type = parseType(objectType);
        requireObjectInProject(type, objectId, projectId);
        return raci.findByObjectTypeAndObjectId(type.name(), objectId);
    }

    /** 带权限校验的未完成责任查询(控制器使用)。 */
    @Transactional(readOnly = true)
    public List<UnfinishedAssignment> listUnfinished(Operator operator, Long projectId, Long userId) {
        permissions.requireProjectPermission(operator, requireId(projectId, "projectId"),
                PermissionCode.PROJECT_VIEW);
        return unfinishedAssignments(projectId, userId);
    }

    /** 项目内用户仍为 RESPONSIBLE/ACCOUNTABLE 的未完成对象,供移出成员/停用用户前的转交校验使用(任务 9.29)。 */
    @Transactional(readOnly = true)
    public List<UnfinishedAssignment> unfinishedAssignments(Long projectId, Long userId) {
        return objects.findUnfinishedAssignments(requireId(projectId, "projectId"),
                requireId(userId, "userId"));
    }

    private Raci insert(DomainObjectType type, Long objectId, Long userId, String role, Long projectId) {
        String typeCode = type.name();
        if (raci.findByObjectTypeAndObjectIdAndUserIdAndRole(typeCode, objectId, userId, role).isPresent()) {
            throw duplicate(userId);
        }
        if (ACCOUNTABLE.equals(role)
                && !raci.findByObjectTypeAndObjectIdAndRole(typeCode, objectId, ACCOUNTABLE).isEmpty()) {
            throw oneAccountable();
        }
        try {
            return raci.saveAndFlush(new Raci(typeCode, objectId, userId, role, projectId));
        } catch (DataIntegrityViolationException e) {
            // 并发下由唯一索引兜底,按冲突类型回报
            if (ACCOUNTABLE.equals(role)
                    && !raci.findByObjectTypeAndObjectIdAndRole(typeCode, objectId, ACCOUNTABLE).isEmpty()
                    && raci.findByObjectTypeAndObjectIdAndUserIdAndRole(typeCode, objectId, userId, role)
                            .isEmpty()) {
                throw oneAccountable();
            }
            throw duplicate(userId);
        }
    }

    private void requireObjectInProject(DomainObjectType type, Long objectId, Long projectId) {
        requireId(objectId, "objectId");
        Long objectProject = objects.projectIdOf(type, objectId)
                .orElseThrow(() -> new ReferentialIntegrityException("对象不存在", "objectId"));
        if (!objectProject.equals(projectId)) {
            throw new ValidationFailedException(MSG_PROJECT_MISMATCH, "projectId");
        }
    }

    private void requireMember(Long projectId, Long userId) {
        if (members.findByProjectIdAndUserId(projectId, userId).isEmpty()) {
            throw new ValidationFailedException(MSG_NOT_MEMBER, "userId");
        }
    }

    private static DomainObjectType parseType(String objectType) {
        DomainObjectType type;
        try {
            type = DomainObjectType.valueOf(objectType == null ? "" : objectType);
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException("不支持的对象类型", "objectType");
        }
        if (!type.supportsRaci()) {
            throw new ValidationFailedException("该对象类型不支持 RACI", "objectType");
        }
        return type;
    }

    private static void requireRole(String role, Set<String> allowed) {
        if (role == null || !allowed.contains(role)) {
            throw new ValidationFailedException("非法的责任角色", "role");
        }
    }

    private static Long requireId(Long id, String field) {
        if (id == null) {
            throw new ValidationFailedException(field + " 不能为空", field);
        }
        return id;
    }

    private static DuplicateKeyException duplicate(Long userId) {
        return new DuplicateKeyException(MSG_DUPLICATE, "userId", userId);
    }

    private static ValidationFailedException oneAccountable() {
        return new ValidationFailedException(MSG_ONE_ACCOUNTABLE, "role");
    }
}
