package com.taskwise.repo;

import com.taskwise.common.exception.AppendOnlyViolationException;
import com.taskwise.domain.AppendOnlyEntity;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

/** 仓库层拒绝对已存在的只追加记录执行 save(即修改),见需求 1.6、1.8、11.7。 */
@Aspect
@Component
public class AppendOnlyGuardAspect {

    @Before("execution(* com.taskwise.repo.AppendOnlyRepository+.save(..))")
    public void rejectUpdate(JoinPoint joinPoint) {
        for (Object arg : joinPoint.getArgs()) {
            check(arg);
        }
    }

    static void check(Object arg) {
        if (arg instanceof AppendOnlyEntity entity && entity.isPersisted()) {
            throw new AppendOnlyViolationException(
                    "只追加表不允许修改: " + entity.getClass().getSimpleName());
        }
    }
}
