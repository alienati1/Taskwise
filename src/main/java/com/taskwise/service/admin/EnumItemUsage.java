package com.taskwise.service.admin;

/** 查询枚举项码值是否已被业务数据引用,使 {@link EnumItemService} 可脱离数据库测试。 */
public interface EnumItemUsage {

    /** 该项目下任一业务记录的 {@code field} 字段是否取值为 {@code code}。 */
    boolean isUsed(Long projectId, String field, String code);
}
