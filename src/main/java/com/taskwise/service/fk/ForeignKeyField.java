package com.taskwise.service.fk;

import java.util.Objects;

/**
 * 写入请求中的一个外键列。
 *
 * @param table         外键所在表名
 * @param column        外键列名
 * @param targetTable   被引用表名
 * @param value         请求值;NULL 或省略该列均表示为 null
 * @param sameProject   非 NULL 时是否要求被引用记录与所属记录同项目
 */
public record ForeignKeyField(String table, String column, String targetTable, Long value, boolean sameProject) {

    public ForeignKeyField {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(targetTable, "targetTable");
    }

    /** 请求省略了该列(语义等同于 NULL)。 */
    public static ForeignKeyField omitted(String table, String column, String targetTable, boolean sameProject) {
        return new ForeignKeyField(table, column, targetTable, null, sameProject);
    }

    /** 形如 {@code TABLE.COLUMN} 的字段名,用于错误提示。 */
    public String qualifiedName() {
        return table + "." + column;
    }
}
