package com.taskwise.service.admin;

import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.repo.EnumItemRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 业务字段写入时校验码值属于该项目、该字段的启用项(需求 24.4、24.5)。 */
@Component
public class EnumItemValidator {

    private final EnumItemRepository items;

    public EnumItemValidator(EnumItemRepository items) {
        this.items = items;
    }

    /** 码值不在启用项中(含 null、停用、不存在)时抛出校验失败,调用方不得继续写入。 */
    @Transactional(readOnly = true)
    public void requireEnabled(Long projectId, String field, String code) {
        if (projectId == null || field == null || code == null
                || !items.existsByProjectIdAndEnumItemFieldAndEnumItemCodeAndEnumItemEnabledFlagTrue(
                        projectId, field, code)) {
            throw new ValidationFailedException("码值无效: " + field + "=" + code, field);
        }
    }
}
