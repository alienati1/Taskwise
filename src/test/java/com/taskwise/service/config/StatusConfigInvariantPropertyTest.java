package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.ReferentialIntegrityException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Status;
import com.taskwise.repo.StatusRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 属性测试:状态配置的初始态与 DONE 态数量不变量。
 *
 * <p>**Validates: Requirements 19.2, 19.3**
 */
class StatusConfigInvariantPropertyTest {

    // Feature: taskwise-core, Property 43: 状态配置的初始态与 DONE 态数量不变量

    private static final Operator CONFIG = new Operator(1L);
    private static final long PROJECT = 10L;
    private static final String TYPE = "STORY";
    private static final String[] CATEGORIES = { "NOT_STARTED", "IN_PROGRESS", "DONE" };

    @Provide
    Arbitrary<List<Integer>> ops() {
        return Arbitraries.integers().between(0, 1_000_000).list().ofMinSize(1).ofMaxSize(40);
    }

    @Property(tries = 200)
    void initialAndDoneInvariantHoldsAfterEveryOperation(@ForAll("ops") List<Integer> ops) {
        List<Status> store = new ArrayList<>();
        long[] nextId = { 1L };
        Set<Long> used = new HashSet<>();

        StatusRepository repo = mock(StatusRepository.class);
        when(repo.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(anyLong(), anyString()))
                .thenAnswer(i -> live(store));
        when(repo.findById(anyLong())).thenAnswer(i -> {
            Long id = i.getArgument(0);
            return live(store).stream().filter(s -> id.equals(s.getStatusId())).findFirst();
        });
        when(repo.findByProjectIdAndStatusObjectTypeAndStatusCode(anyLong(), anyString(), anyString()))
                .thenAnswer(i -> {
                    String code = i.getArgument(2);
                    return live(store).stream().filter(s -> code.equals(s.getStatusCode())).findFirst();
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
        when(usage.countUsage(any())).thenAnswer(i -> used.contains((Long) i.getArgument(0)) ? 2L : 0L);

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
        StatusService service = new StatusService(repo, usage, permissions);

        // 初始合法配置:一个初始 NOT_STARTED、一个 DONE
        service.create(CONFIG, PROJECT, TYPE, "TODO", "TODO", "NOT_STARTED", true, 0);
        service.create(CONFIG, PROJECT, TYPE, "DONE", "DONE", "DONE", false, 1);
        assertInvariant(store);

        for (int v : ops) {
            int kind = v % 5;
            int idx = (v / 5) % 8;
            String category = CATEGORIES[(v / 40) % 3];
            boolean flag = ((v / 120) % 2) == 1;

            List<Status> current = live(store);
            Status target = current.get(idx % current.size());
            Long id = target.getStatusId();
            Long version = target.getRowVersion();
            if (flag && idx % 3 == 0) {
                used.add(id);
            }
            List<String> before = snapshot(store);

            boolean accepted = true;
            try {
                switch (kind) {
                    case 0 -> service.create(CONFIG, PROJECT, TYPE, "C" + idx, "name" + idx, category, flag, idx);
                    case 1 -> service.update(CONFIG, id, "renamed" + idx, category, idx, version);
                    case 2 -> service.setInitial(CONFIG, id, version);
                    case 3 -> accepted = service.disable(CONFIG, id, version, flag).applied();
                    default -> service.delete(CONFIG, id);
                }
            } catch (ValidationFailedException | ReferentialIntegrityException | DuplicateKeyException e) {
                accepted = false;
            }

            if (!accepted) {
                assertThat(snapshot(store)).isEqualTo(before);
            }
            assertInvariant(store);
        }
    }

    private static List<Status> live(List<Status> store) {
        List<Status> list = new ArrayList<>();
        for (Status s : store) {
            if (!s.isDeletedFlag()) {
                list.add(s);
            }
        }
        return list;
    }

    private static void assertInvariant(List<Status> store) {
        List<Status> live = live(store);
        assertThat(live.stream().filter(Status::isStatusInitialFlag).count()).isEqualTo(1L);
        assertThat(live.stream()
                .filter(s -> s.isStatusEnabledFlag() && "DONE".equals(s.getStatusCategory())).count())
                .isGreaterThanOrEqualTo(1L);
    }

    private static List<String> snapshot(List<Status> store) {
        List<String> out = new ArrayList<>();
        for (Status s : store) {
            out.add(s.getStatusId() + "|" + s.getStatusCode() + "|" + s.getStatusName() + "|"
                    + s.getStatusCategory() + "|" + s.isStatusInitialFlag() + "|" + s.isStatusEnabledFlag() + "|"
                    + s.getStatusSortNo() + "|" + s.isDeletedFlag());
        }
        return out;
    }
}
