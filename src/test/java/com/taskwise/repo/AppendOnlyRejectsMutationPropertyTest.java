package com.taskwise.repo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskwise.common.exception.AppendOnlyViolationException;
import com.taskwise.domain.AppendOnlyEntity;
import com.taskwise.domain.ArchiveJobLog;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * Feature: taskwise-core, Property 4: 只追加表拒绝任何修改与删除
 *
 * <p>不依赖数据库:对仓库层守卫、实体回调与仓库接口形状做断言。
 * STATUS_LOG、STORY_CHANGE_LOG、TEST_CASE_RUN 的实体尚未创建,它们共用同一基类 AppendOnlyEntity
 * 与同一 AppendOnlyRepository 守卫,此处以现有的 ARCHIVE_JOB_LOG 作为代表实体验证。
 *
 * <p><b>Validates: Requirements 1.6, 1.8, 11.7</b>
 */
class AppendOnlyRejectsMutationPropertyTest {

    @Provide
    Arbitrary<ArchiveJobLog> newLogs() {
        Arbitrary<Long> orgIds = Arbitraries.longs().between(1L, 1_000_000L);
        Arbitrary<LocalDateTime> times = Arbitraries.longs().between(0L, 4_000_000_000L)
                .map(s -> LocalDateTime.of(1990, 1, 1, 0, 0).plusSeconds(s));
        return Combinators.combine(orgIds, times).as(ArchiveJobLog::start);
    }

    private static void invokeCallback(AppendOnlyEntity entity, String name) throws Exception {
        Method m = AppendOnlyEntity.class.getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(entity);
    }

    private static ArchiveJobLogRepository repoWithNoRunningRow() {
        return (ArchiveJobLogRepository) Proxy.newProxyInstance(
                AppendOnlyRejectsMutationPropertyTest.class.getClassLoader(),
                new Class<?>[] {ArchiveJobLogRepository.class},
                (proxy, method, args) -> {
                    if (method.isDefault()) {
                        return MethodHandles.privateLookupIn(ArchiveJobLogRepository.class, MethodHandles.lookup())
                                .unreflectSpecial(method, ArchiveJobLogRepository.class)
                                .bindTo(proxy).invokeWithArguments(args);
                    }
                    return 0; // applyFinish: 没有匹配的 RUNNING 记录(记录已结束)
                });
    }

    // Feature: taskwise-core, Property 4: 只追加表拒绝任何修改与删除
    @Property(tries = 100)
    void persistedRecordsRejectSaveUpdateAndRemove(@ForAll("newLogs") ArchiveJobLog log) throws Exception {
        // 新记录可追加;状态不变
        AppendOnlyGuardAspect.check(log);
        assertThat(log.isPersisted()).isFalse();

        invokeCallback(log, "markPersisted");
        assertThat(log.isPersisted()).isTrue();

        ArchiveJobLog.Status statusBefore = log.getStatus();
        long movedBefore = log.getMovedCount();
        LocalDateTime startBefore = log.getStartTime();

        // 对已存在记录的 save(修改)被拒绝
        assertThatThrownBy(() -> AppendOnlyGuardAspect.check(log))
                .isInstanceOf(AppendOnlyViolationException.class);
        // JPA 更新/删除回调被拒绝
        for (String name : new String[] {"rejectUpdate", "rejectRemove"}) {
            assertThatThrownBy(() -> invokeCallback(log, name))
                    .hasCauseInstanceOf(AppendOnlyViolationException.class);
        }

        // 记录保持不变
        assertThat(log.getStatus()).isEqualTo(statusBefore);
        assertThat(log.getMovedCount()).isEqualTo(movedBefore);
        assertThat(log.getStartTime()).isEqualTo(startBefore);
    }

    // Feature: taskwise-core, Property 4: 只追加表拒绝任何修改与删除
    @Property(tries = 100)
    void finishedRecordsCannotBeModifiedAgain(
            @ForAll("finalStatuses") ArchiveJobLog.Status status,
            @ForAll @net.jqwik.api.constraints.LongRange(min = 0, max = 1_000_000) long moved,
            @ForAll @net.jqwik.api.constraints.LongRange(min = 1, max = 1_000_000) long id) {
        assertThatThrownBy(() -> repoWithNoRunningRow().finish(id, status, LocalDateTime.now(), moved, null))
                .isInstanceOf(AppendOnlyViolationException.class);
    }

    @Provide
    Arbitrary<ArchiveJobLog.Status> finalStatuses() {
        return Arbitraries.of(ArchiveJobLog.Status.SUCCESS, ArchiveJobLog.Status.FAIL);
    }

    // Feature: taskwise-core, Property 4: 只追加表拒绝任何修改与删除
    @Property(tries = 1)
    void repositoryExposesNoDeleteMethods() {
        for (Class<?> repo : new Class<?>[] {AppendOnlyRepository.class, ArchiveJobLogRepository.class}) {
            for (Method m : repo.getMethods()) {
                String n = m.getName().toLowerCase();
                assertThat(n).as("%s.%s", repo.getSimpleName(), m.getName())
                        .doesNotStartWith("delete")
                        .doesNotStartWith("remove");
            }
        }
    }
}
