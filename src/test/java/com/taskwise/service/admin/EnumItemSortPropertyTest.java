package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskwise.domain.EnumItem;
import com.taskwise.repo.EnumItemRepository;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.security.PermissionChecker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

/**
 * 属性测试:枚举项按 SORT_NO 排序(Property 63)。
 *
 * <p>排序由仓储派生查询 {@code ...OrderByEnumItemSortNoAscEnumItemIdAsc} 完成,服务层不再二次排序。
 * 因此:(1) 断言服务调用的正是该查询方法(名称含 SORT_NO 升序);(2) 以内存仓储按该方法名语义
 * (按项目+字段过滤、SORT_NO 升序)作答,断言服务返回的列表严格升序且只含该项目、该字段的项。
 */
class EnumItemSortPropertyTest {

    private static final String[] FIELDS = {"TICKET_TYPE", "TASK_PRIORITY", "BUG_CLOSE_REASON"};

    /** 仓储方法名即排序契约,防止被改成不排序或降序。 */
    @Test
    void repositoryQueryIsOrderedBySortNoAscending() throws Exception {
        assertThat(EnumItemRepository.class.getMethod(
                "findByProjectIdAndEnumItemFieldOrderByEnumItemSortNoAscEnumItemIdAsc", Long.class, String.class))
                .isNotNull();
    }

    // Feature: taskwise-core, Property 63: 枚举项按 SORT_NO 排序
    // **Validates: Requirements 24.9**
    @Property(tries = 200)
    void listIsAscendingBySortNoWithinProjectAndField(@ForAll("pool") List<int[]> rows,
            @ForAll("projectId") int projectId, @ForAll("fieldIdx") int fieldIdx) {
        List<EnumItem> all = new ArrayList<>();
        for (int[] r : rows) {
            all.add(new EnumItem((long) r[0], FIELDS[r[1]], "C" + all.size(), "N" + all.size(), r[2]));
        }
        String field = FIELDS[fieldIdx];

        EnumItemRepository repo = mock(EnumItemRepository.class);
        when(repo.findByProjectIdAndEnumItemFieldOrderByEnumItemSortNoAscEnumItemIdAsc(anyLong(), anyString()))
                .thenAnswer(inv -> {
                    Long pid = inv.getArgument(0);
                    String f = inv.getArgument(1);
                    List<EnumItem> out = new ArrayList<>();
                    for (EnumItem e : all) {
                        if (e.getProjectId().equals(pid) && e.getEnumItemField().equals(f)) {
                            out.add(e);
                        }
                    }
                    out.sort(Comparator.comparing(EnumItem::getEnumItemSortNo));
                    return out;
                });
        EnumItemService service = new EnumItemService(repo, mock(ProjectRepository.class),
                mock(EnumItemUsage.class), mock(PermissionChecker.class));

        List<EnumItem> result = service.list((long) projectId, field);

        long expectedCount = all.stream()
                .filter(e -> e.getProjectId() == projectId && e.getEnumItemField().equals(field)).count();
        assertThat(result).hasSize((int) expectedCount);
        assertThat(result).allSatisfy(e -> {
            assertThat(e.getProjectId()).isEqualTo((long) projectId);
            assertThat(e.getEnumItemField()).isEqualTo(field);
        });
        for (int i = 1; i < result.size(); i++) {
            assertThat(result.get(i - 1).getEnumItemSortNo())
                    .isLessThanOrEqualTo(result.get(i).getEnumItemSortNo());
        }
    }

    @Provide
    Arbitrary<List<int[]>> pool() {
        Arbitrary<int[]> row = Arbitraries.integers().between(1, 3).flatMap(p ->
                Arbitraries.integers().between(0, FIELDS.length - 1).flatMap(f ->
                        Arbitraries.integers().between(-5, 50).map(s -> new int[] {p, f, s})));
        return row.list().ofMaxSize(30);
    }

    @Provide
    Arbitrary<Integer> projectId() {
        return Arbitraries.integers().between(1, 3);
    }

    @Provide
    Arbitrary<Integer> fieldIdx() {
        return Arbitraries.integers().between(0, FIELDS.length - 1);
    }
}
