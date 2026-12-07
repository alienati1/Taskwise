package com.taskwise.service.admin;

import com.taskwise.common.exception.OptimisticLockConflictException;
import com.taskwise.common.exception.OptimisticLockTranslator;
import com.taskwise.domain.BaseEntity;

/** 更新请求携带的 ROW_VERSION 与存储值比对(需求 1.2、1.3)。 */
final class VersionCheck {

    private VersionCheck() {
    }

    static void require(BaseEntity stored, Long submitted) {
        if (submitted == null || !submitted.equals(stored.getRowVersion())) {
            throw new OptimisticLockConflictException(OptimisticLockTranslator.MESSAGE);
        }
    }
}
