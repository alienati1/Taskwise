package com.taskwise.service.fk;

import com.taskwise.common.exception.ReferentialIntegrityException;
import java.util.Collection;
import java.util.Set;

/**
 * 外键可空性与引用校验(需求 28)。
 *
 * <ul>
 *   <li>仅 {@link #NULLABLE_FOREIGN_KEYS} 中的外键列允许为 NULL(28.1)。</li>
 *   <li>白名单外的外键为 NULL 或省略时拒绝,错误指明列名(28.2)。</li>
 *   <li>非 NULL 值须在被引用表中存在(28.3),要求同项目的还须与所属项目一致(Property 9)。</li>
 *   <li>白名单内取值 NULL 时直接接受,不查询被引用记录(28.4)。</li>
 * </ul>
 *
 * 校验在任何写入之前执行;抛出异常时调用方事务回滚,数据保持不变。
 */
public class ForeignKeyValidator {

    /** 需求 28.1 的可空外键白名单,格式 {@code TABLE.COLUMN}。 */
    public static final Set<String> NULLABLE_FOREIGN_KEYS = Set.of(
            "USER.DEP_ID",
            "REQUIREMENT.MODULE_ID",
            "STORY.SPRINT_ID",
            "STORY.RELEASE_ID",
            "TEST_CASE_RUN.SPRINT_ID",
            "BUG.TEST_CASE_RUN_ID",
            "BUG.STORY_ID",
            "BUG.ENV_ID",
            "BUG.SPRINT_ID",
            "BUG.FOUND_RELEASE_ID",
            "BUG.RELEASE_ID",
            "ATTACHMENT.ATTACHMENT_OBJECT_ID",
            "NOTIFY_RECORD.USER_ID",
            "OPERATION_LOG.ORG_ID",
            "OPERATION_LOG.PROJECT_ID");

    private final ReferenceLookup lookup;

    public ForeignKeyValidator(ReferenceLookup lookup) {
        this.lookup = lookup;
    }

    /** 外键列是否在可空白名单内。 */
    public static boolean isNullable(String table, String column) {
        return NULLABLE_FOREIGN_KEYS.contains(table + "." + column);
    }

    /**
     * 校验一次写入请求涉及的全部外键列。
     *
     * @param fields          请求涉及表的全部外键列(省略的列以 null 值传入)
     * @param ownerProjectId  所属记录的项目 ID;为 null 时不做同项目校验
     * @throws ReferentialIntegrityException 任一外键违规,错误中带违规列名
     */
    public void validate(Collection<ForeignKeyField> fields, Long ownerProjectId) {
        for (ForeignKeyField field : fields) {
            validateField(field, ownerProjectId);
        }
    }

    private void validateField(ForeignKeyField field, Long ownerProjectId) {
        String name = field.qualifiedName();
        if (field.value() == null) {
            if (isNullable(field.table(), field.column())) {
                return; // 28.4:NULL 不触发存在性校验
            }
            throw new ReferentialIntegrityException(
                    "外键 " + name + " 为必填,不允许为 NULL 或省略", name);
        }
        ReferenceLookup.ReferenceInfo info = lookup.find(field.targetTable(), field.value())
                .orElseThrow(() -> new ReferentialIntegrityException(
                        "外键 " + name + " 引用的 " + field.targetTable() + "(" + field.value() + ") 不存在", name));
        if (field.sameProject() && ownerProjectId != null && !ownerProjectId.equals(info.projectId())) {
            throw new ReferentialIntegrityException(
                    "外键 " + name + " 引用的 " + field.targetTable() + "(" + field.value() + ") 与所属记录不在同一项目", name);
        }
    }
}
