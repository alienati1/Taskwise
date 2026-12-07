package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Status;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 属性测试:状态的停用与删除限制。
 *
 * <p>**Validates: Requirements 19.4, 19.5, 19.6**
 */
class StatusDisableDeletePropertyTest {

    // Feature: taskwise-core, Property 44: 状态的停用与删除限制

    private static final Operator CONFIG = new Operator(1L);
    private static final long PROJECT = 10L;
    private static final String TYPE = "TICKET";

    private final List<Status> store = new ArrayList<>();
    private final Map<Long, Long> usageByStatus = new HashMap<>();
    private StatusService service;

    @Provide
    Arbitrary<Long> usageCounts() {
        return Arbitraries.longs().between(1L, 1000L);
    }

    /** 已被使用的状态:删除恒被拒绝,状态保持未删除。 */
    @Property(tries = 100)
    void usedStatusCanNeverBeDeleted(@ForAll("usageCounts") long used, @ForAll boolean pickDone) {
        setUp();
        Status target = find(pickDone ? "DONE2" : "MID");
        usageByStatus.put(target.getStatusId(), used);

        assertThatThrownBy(() -> service.delete(CONFIG, target.getStatusId()))
                .isInstanceOf(ReferentialIntegrityException.class);
        assertThat(target.isDeletedFlag()).isFalse();
        assertThat(target.isStatusEnabledFlag()).isTrue();
    }

    /** 初始状态:停用恒被拒绝(无论是否确认、是否被使用)。 */
    @Property(tries = 100)
    void initialStatusCanNeverBeDisabled(@ForAll boolean confirmed, @ForAll boolean inUse,
            @ForAll("usageCounts") long used) {
        setUp();
        Status initial = find("TODO");
        if (inUse) {
            usageByStatus.put(initial.getStatusId(), used);
        }

        assertThatThrownBy(() -> service.disable(CONFIG, initial.getStatusId(), initial.getRowVersion(), confirmed))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(initial.isStatusEnabledFlag()).isTrue();
        assertThat(initial.isStatusInitialFlag()).isTrue();
    }

    /** 停用被使用的状态:未确认时返回受影响数量且保持启用;确认后才停用。 */
    @Property(tries = 100)
    void disablingUsedStatusRequiresConfirmation(@ForAll("usageCounts") long used) {
        setUp();
        Status target = find("MID");
        usageByStatus.put(target.getStatusId(), used);

        StatusService.DisableOutcome cancelled = service.disable(CONFIG, target.getStatusId(),
                target.getRowVersion(), false);
        assertThat(cancelled.applied()).isFalse();
        assertThat(cancelled.affectedCount()).isEqualTo(used);
        assertThat(service.previewDisable(CONFIG, target.getStatusId())).isEqualTo(used);
        assertThat(target.isStatusEnabledFlag()).isTrue();

        StatusService.DisableOutcome confirmed = service.disable(CONFIG, target.getStatusId(),
                target.getRowVersion(), true);
        assertThat(confirmed.applied()).isTrue();
        assertThat(confirmed.affectedCount()).isEqualTo(used);
        assertThat(target.isStatusEnabledFlag()).isFalse();
        assertThat(target.isDeletedFlag()).isFalse();
    }

    private Status find(String code) {
        return store.stream().filter(s -> code.equals(s.getStatusCode())).findFirst().orElseThrow();
    }

    private void setUp() {
        store.clear();
        usageByStatus.clear();
        long[] nextId = { 1L };

        StatusRepository repo = mock(StatusRepository.class);
        when(repo.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(anyLong(), anyString()))
                .thenAnswer(i -> live());
        when(repo.findById(anyLong())).thenAnswer(i -> {
            Long id = i.getArgument(0);
            return live().stream().filter(s -> id.equals(s.getStatusId())).findFirst();
        });
        when(repo.findByProjectIdAndStatusObjectTypeAndStatusCode(anyLong(), anyString(), anyString()))
                .thenAnswer(i -> {
                    String code = i.getArgument(2);
                    return live().stream().filter(s -> code.equals(s.getStatusCode())).findFirst();
                });
        when(repo.saveAndFlush(any(Status.class))).thenAnswer(i -> {
            Status s = i.getArgument(0);
            if (s.getStatusId() == null) {
                ReflectionTestUtils.setField(s, "statusId", nextId[0]++);
                s.setRowVersion(0L);
                store.add(s);
            }
            return s;
        });

        StatusUsageLookup usage = mock(StatusUsageLookup.class);
        when(usage.countUsage(any())).thenAnswer(i -> usageByStatus.getOrDefault((Long) i.getArgument(0), 0L));

        PermissionChecker permissions = new PermissionChecker(new PermissionDataSource() {
            @Override
            public boolean isActiveUser(long userId) {
                return true;
            }

            @Override
            public boolean isOrgAdmin(long userId) {
                return false;
            }

            @Override
            public Set<PermissionCode> projectPermissions(long userId, long projectId) {
                return Set.of(PermissionCode.PROJECT_CONFIG);
            }
        });
        service = new StatusService(repo, usage, permissions);

        service.create(CONFIG, PROJECT, TYPE, "TODO", "TODO", "NOT_STARTED", true, 0);
        service.create(CONFIG, PROJECT, TYPE, "MID", "MID", "IN_PROGRESS", false, 1);
        service.create(CONFIG, PROJECT, TYPE, "DONE", "DONE", "DONE", false, 2);
        service.create(CONFIG, PROJECT, TYPE, "DONE2", "DONE2", "DONE", false, 3);
    }

    private List<Status> live() {
        List<Status> list = new ArrayList<>();
        for (Status s : store) {
            if (!s.isDeletedFlag()) {
                list.add(s);
            }
        }
        return list;
    }
}
