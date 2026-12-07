package com.taskwise.service.admin;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.EnumItem;
import com.taskwise.repo.EnumItemRepository;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 项目枚举项配置(需求 24)。仅类型、来源、优先级、关闭原因字段可自定义;其余字典为固定枚举。
 * 写操作需要 PROJECT_CONFIG 权限;权限不足时不做任何写入。
 */
@Service
public class EnumItemService {

    /** 与 V3 CK_ENUM_ITEM_FIELD 一致的可自定义字段。 */
    public static final Set<String> CUSTOMIZABLE_FIELDS = Set.of(
            "TICKET_TYPE", "REQUIREMENT_TYPE", "STORY_TYPE", "TASK_TYPE", "TEST_CASE_TYPE", "BUG_TYPE",
            "RELEASE_TYPE", "REQUIREMENT_SOURCE",
            "TICKET_PRIORITY", "REQUIREMENT_PRIORITY", "STORY_PRIORITY", "TASK_PRIORITY", "BUG_PRIORITY",
            "TEST_CASE_PRIORITY",
            "TICKET_CLOSE_REASON", "REQUIREMENT_CLOSE_REASON", "STORY_CLOSE_REASON", "BUG_CLOSE_REASON");

    public static final int CODE_MAX = 50;
    public static final int NAME_MAX = 100;

    private final EnumItemRepository items;
    private final ProjectRepository projects;
    private final EnumItemUsage usage;
    private final PermissionChecker permissions;

    public EnumItemService(EnumItemRepository items, ProjectRepository projects, EnumItemUsage usage,
            PermissionChecker permissions) {
        this.items = items;
        this.projects = projects;
        this.usage = usage;
        this.permissions = permissions;
    }

    @Transactional
    public EnumItem create(Operator operator, Long projectId, String field, String code, String name,
            Integer sortNo) {
        permissions.requireProjectPermission(operator, projectId, PermissionCode.PROJECT_CONFIG);
        requireCustomizable(field);
        requireText(code, CODE_MAX, "enumItemCode");
        requireText(name, NAME_MAX, "enumItemName");
        if (sortNo == null) {
            throw new ValidationFailedException("ENUM_ITEM_SORT_NO 不能为空", "enumItemSortNo");
        }
        if (!projects.existsById(projectId)) {
            throw new ReferentialIntegrityException("项目不存在", "projectId");
        }
        if (items.findByProjectIdAndEnumItemFieldAndEnumItemCode(projectId, field, code).isPresent()) {
            throw duplicate(field, code);
        }
        try {
            return items.saveAndFlush(new EnumItem(projectId, field, code, name, sortNo));
        } catch (DataIntegrityViolationException e) {
            throw duplicate(field, code);
        }
    }

    /**
     * 修改名称、排序号、启用状态。enumItemCode 仅用于识别"试图修改编码"的请求:非 null 且与原值不同即拒绝。
     * 停用不影响已有数据;停用会使该字段启用项为 0 时拒绝。
     */
    @Transactional
    public EnumItem update(Operator operator, Long enumItemId, String code, String name, Integer sortNo,
            boolean enabled, Long rowVersion) {
        EnumItem item = get(enumItemId);
        permissions.requireProjectPermission(operator, item.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireCustomizable(item.getEnumItemField());
        VersionCheck.require(item, rowVersion);
        if (code != null && !code.equals(item.getEnumItemCode())) {
            throw new ValidationFailedException("ENUM_ITEM_CODE 创建后不可修改", "enumItemCode");
        }
        requireText(name, NAME_MAX, "enumItemName");
        if (sortNo == null) {
            throw new ValidationFailedException("ENUM_ITEM_SORT_NO 不能为空", "enumItemSortNo");
        }
        if (item.isEnumItemEnabledFlag() && !enabled) {
            requireAnotherEnabled(item);
        }
        item.setEnumItemName(name);
        item.setEnumItemSortNo(sortNo);
        item.setEnumItemEnabledFlag(enabled);
        try {
            return items.saveAndFlush(item);
        } catch (RuntimeException e) {
            throw OptimisticLockTranslator.translate(e);
        }
    }

    /** 已被业务数据引用的枚举项只能停用;删除最后一个启用项同样会使启用项归零,一并拒绝。 */
    @Transactional
    public void delete(Operator operator, Long enumItemId) {
        EnumItem item = get(enumItemId);
        permissions.requireProjectPermission(operator, item.getProjectId(), PermissionCode.PROJECT_CONFIG);
        requireCustomizable(item.getEnumItemField());
        if (usage.isUsed(item.getProjectId(), item.getEnumItemField(), item.getEnumItemCode())) {
            throw new ValidationFailedException("枚举项已被使用,仅允许停用", "enumItemId");
        }
        if (item.isEnumItemEnabledFlag()) {
            requireAnotherEnabled(item);
        }
        items.softDelete(item);
    }

    @Transactional(readOnly = true)
    public EnumItem get(Long enumItemId) {
        return items.findById(enumItemId)
                .orElseThrow(() -> new ReferentialIntegrityException("枚举项不存在", "enumItemId"));
    }

    /** 按 ENUM_ITEM_SORT_NO 升序返回(含停用项,供配置界面与历史名称显示)。 */
    @Transactional(readOnly = true)
    public List<EnumItem> list(Long projectId, String field) {
        requireCustomizable(field);
        return items.findByProjectIdAndEnumItemFieldOrderByEnumItemSortNoAscEnumItemIdAsc(projectId, field);
    }

    private void requireAnotherEnabled(EnumItem item) {
        if (items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(item.getProjectId(),
                item.getEnumItemField()) <= 1) {
            throw new ValidationFailedException("每个字段至少需保留 1 个启用项: " + item.getEnumItemField(),
                    "enumItemEnabledFlag");
        }
    }

    private static void requireCustomizable(String field) {
        if (field == null || !CUSTOMIZABLE_FIELDS.contains(field)) {
            throw new ValidationFailedException("该字段为固定枚举或不存在,不可自定义枚举项: " + field,
                    "enumItemField");
        }
    }

    private static void requireText(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(field + " 不能为空", field);
        }
        if (value.length() > max) {
            throw new ValidationFailedException(field + " 超过 " + max + " 个字符", field);
        }
    }

    private static DuplicateKeyException duplicate(String field, String code) {
        return new DuplicateKeyException("同一项目、字段下 ENUM_ITEM_CODE 重复: " + field + "/" + code,
                "enumItemCode", code);
    }
}
