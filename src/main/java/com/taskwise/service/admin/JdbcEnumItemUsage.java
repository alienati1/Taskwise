package com.taskwise.service.admin;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 通过业务表同名列判断码值是否被引用。ENUM_ITEM_FIELD 与业务表列同名,表名由字段前缀确定;
 * 字段名先经白名单校验,不会拼入外部输入。已逻辑删除的记录仍保留码值,因此一并计入。
 */
@Component
public class JdbcEnumItemUsage implements EnumItemUsage {

    private static final List<String> TABLES =
            List.of("TICKET", "REQUIREMENT", "STORY", "TASK", "TEST_CASE", "BUG", "RELEASE");

    private final JdbcTemplate jdbc;

    public JdbcEnumItemUsage(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isUsed(Long projectId, String field, String code) {
        if (!EnumItemService.CUSTOMIZABLE_FIELDS.contains(field)) {
            throw new IllegalArgumentException("不支持的枚举字段: " + field);
        }
        String table = TABLES.stream().filter(t -> field.startsWith(t + "_")).findFirst()
                .orElseThrow(() -> new IllegalStateException("枚举字段未映射到业务表: " + field));
        String sql = "SELECT COUNT(*) FROM " + table + " WHERE PROJECT_ID = ? AND " + field + " = ?";
        Long n = jdbc.queryForObject(sql, Long.class, projectId, code);
        return n != null && n > 0;
    }
}
