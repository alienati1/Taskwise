package com.taskwise.repo;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.AppendOnlyViolationException;
import com.taskwise.domain.ArchiveJobLog;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** 需求 1.6、1.8、11.7、23.7:只追加表保护的单元测试(不依赖数据库)。 */
class AppendOnlyGuardTest {

    private static ArchiveJobLog persistedLog() throws Exception {
        ArchiveJobLog log = ArchiveJobLog.start(1L, LocalDateTime.of(2024, 1, 1, 0, 0));
        var m = com.taskwise.domain.AppendOnlyEntity.class.getDeclaredMethod("markPersisted");
        m.setAccessible(true);
        m.invoke(log);
        return log;
    }

    @Test
    void saveOfNewEntityIsAllowed() {
        ArchiveJobLog log = ArchiveJobLog.start(1L, LocalDateTime.now());
        assertThatCode(() -> AppendOnlyGuardAspect.check(log)).doesNotThrowAnyException();
    }

    @Test
    void saveOfPersistedEntityIsRejected() throws Exception {
        ArchiveJobLog log = persistedLog();
        assertThatThrownBy(() -> AppendOnlyGuardAspect.check(log))
                .isInstanceOf(AppendOnlyViolationException.class);
    }

    @Test
    void entityCallbacksRejectUpdateAndRemove() throws Exception {
        ArchiveJobLog log = persistedLog();
        for (String name : new String[] {"rejectUpdate", "rejectRemove"}) {
            var m = com.taskwise.domain.AppendOnlyEntity.class.getDeclaredMethod(name);
            m.setAccessible(true);
            assertThatThrownBy(() -> m.invoke(log))
                    .hasCauseInstanceOf(AppendOnlyViolationException.class);
        }
    }

    @Test
    void finishRejectsNonTerminalStatusAndNegativeCount() {
        ArchiveJobLogRepository repo = (ArchiveJobLogRepository) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {ArchiveJobLogRepository.class},
                (proxy, method, args) -> {
                    if (method.isDefault()) {
                        return java.lang.invoke.MethodHandles.privateLookupIn(
                                        ArchiveJobLogRepository.class, java.lang.invoke.MethodHandles.lookup())
                                .unreflectSpecial(method, ArchiveJobLogRepository.class)
                                .bindTo(proxy).invokeWithArguments(args);
                    }
                    return 0; // applyFinish: 无匹配的 RUNNING 记录
                });
        LocalDateTime now = LocalDateTime.now();
        assertThatThrownBy(() -> repo.finish(1L, ArchiveJobLog.Status.RUNNING, now, 0, null))
                .isInstanceOf(AppendOnlyViolationException.class);
        assertThatThrownBy(() -> repo.finish(1L, ArchiveJobLog.Status.SUCCESS, now, -1, null))
                .isInstanceOf(AppendOnlyViolationException.class);
        assertThatThrownBy(() -> repo.finish(1L, ArchiveJobLog.Status.SUCCESS, now, 5, null))
                .isInstanceOf(AppendOnlyViolationException.class);
    }
}
