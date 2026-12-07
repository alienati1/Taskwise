package com.taskwise.common.exception;

import jakarta.persistence.OptimisticLockException;
import org.hibernate.StaleObjectStateException;
import org.hibernate.StaleStateException;
import org.springframework.dao.OptimisticLockingFailureException;

/** 将 Hibernate/JPA/Spring 的乐观锁异常转换为"版本冲突"领域异常(需求 1.3)。 */
public final class OptimisticLockTranslator {
    public static final String MESSAGE = "数据已被他人修改,请刷新后重试";

    private OptimisticLockTranslator() {}

    public static boolean isOptimisticLockFailure(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof OptimisticLockingFailureException
                    || c instanceof OptimisticLockException
                    || c instanceof StaleObjectStateException
                    || c instanceof StaleStateException) {
                return true;
            }
            if (c.getCause() == c) {
                break;
            }
        }
        return false;
    }

    /** 若是乐观锁失败则返回领域异常,否则原样返回。 */
    public static RuntimeException translate(RuntimeException e) {
        return isOptimisticLockFailure(e) ? new OptimisticLockConflictException(MESSAGE) : e;
    }
}
