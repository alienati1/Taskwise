package com.taskwise.service.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.Status;
import com.taskwise.domain.StatusTransition;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.repo.ProjectRoleRepository;
import com.taskwise.repo.StatusRepository;
import com.taskwise.repo.StatusTransitionRepository;
import com.taskwise.repo.StatusTransitionRoleRepository;
import com.taskwise.repo.StatusTransitionRuleRepository;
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
 * 属性测试:流转配置的唯一性、自环与跨类型校验。
 *
 * <p>**Validates: Requirements 20.3, 20.4, 20.5**
 */
class StatusTransitionConfigPropertyTest {

    // Feature: taskwise-core, Property 45: 流转配置的唯一性、自环与跨类型校验

    private static final Operator CONFIG = new Operator(1L);
    private static final long PROJECT = 10L;
    private static final String TYPE = "STORY";
    /** 有效状态 id 为 1..4;0、5 以及 99 不属于该项目与对象类型。 */
    private static final long VALID_MAX = 4L;

    @Provide
    Arbitrary<List<long[]>> attempts() {
        Arbitrary<Long> ids = Arbitraries.of(0L, 1L, 2L, 3L, 4L, 5L, 99L);
        return Combinators2.pair(ids).list().ofMinSize(1).ofMaxSize(40);
    }

    /** 小工具:把两个同分布的 id 组合成 long[2]。 */
    private static final class Combinators2 {
        static Arbitrary<long[]> pair(Arbitrary<Long> ids) {
            return net.jqwik.api.Combinators.combine(ids, ids).as((a, b) -> new long[] { a, b });
        }
    }

    private static Status status(long id) {
        Status s = new Status(PROJECT, TYPE, "S" + id, "S" + id, "IN_PROGRESS", id == 1L, 0);
        ReflectionTestUtils.setField(s, "statusId", id);
        return s;
    }

    @Property(tries = 200)
    void createEnforcesUniquenessSelfLoopAndScope(@ForAll("attempts") List<long[]> attempts) {
        List<StatusTransition> store = new ArrayList<>();
        StatusTransitionRepository transitions = mock(StatusTransitionRepository.class);
        StatusRepository statuses = mock(StatusRepository.class);
        List<Status> valid = new ArrayList<>();
        for (long id = 1; id <= VALID_MAX; id++) {
            valid.add(status(id));
        }
        when(statuses.findByProjectIdAndStatusObjectTypeOrderByStatusSortNoAscStatusIdAsc(anyLong(), anyString()))
                .thenReturn(valid);
        when(transitions.findByProjectIdAndStatusObjectTypeAndFromStatusIdAndToStatusId(anyLong(), anyString(),
                anyLong(), anyLong())).thenAnswer(i -> {
                    Long from = i.getArgument(2);
                    Long to = i.getArgument(3);
                    return store.stream()
                            .filter(t -> from.equals(t.getFromStatusId()) && to.equals(t.getToStatusId()))
                            .findFirst();
                });
        when(transitions.saveAndFlush(any(StatusTransition.class))).thenAnswer(i -> {
            StatusTransition t = i.getArgument(0);
            store.add(t);
            return t;
        });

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
        StatusTransitionService service = new StatusTransitionService(transitions,
                mock(StatusTransitionRoleRepository.class), mock(StatusTransitionRuleRepository.class), statuses,
                mock(ProjectRepository.class), mock(ProjectRoleRepository.class), permissions);

        Set<String> model = new HashSet<>();
        for (long[] a : attempts) {
            long from = a[0];
            long to = a[1];
            boolean inScope = from >= 1 && from <= VALID_MAX && to >= 1 && to <= VALID_MAX;
            int before = store.size();
            if (!inScope || from == to) {
                assertThatThrownBy(() -> service.create(CONFIG, PROJECT, TYPE, from, to, null))
                        .isInstanceOf(ValidationFailedException.class);
                assertThat(store).hasSize(before);
            } else if (model.contains(from + ">" + to)) {
                assertThatThrownBy(() -> service.create(CONFIG, PROJECT, TYPE, from, to, null))
                        .isInstanceOf(DuplicateKeyException.class);
                assertThat(store).hasSize(before);
            } else {
                StatusTransition t = service.create(CONFIG, PROJECT, TYPE, from, to, null);
                assertThat(t.getFromStatusId()).isEqualTo(from);
                assertThat(t.getToStatusId()).isEqualTo(to);
                model.add(from + ">" + to);
                assertThat(store).hasSize(before + 1);
            }
        }

        Set<String> keys = new HashSet<>();
        for (StatusTransition t : store) {
            assertThat(t.getFromStatusId()).isNotEqualTo(t.getToStatusId());
            assertThat(t.getFromStatusId()).isBetween(1L, VALID_MAX);
            assertThat(t.getToStatusId()).isBetween(1L, VALID_MAX);
            assertThat(keys.add(t.getFromStatusId() + ">" + t.getToStatusId())).isTrue();
        }
        assertThat(keys).isEqualTo(model);
    }
}
