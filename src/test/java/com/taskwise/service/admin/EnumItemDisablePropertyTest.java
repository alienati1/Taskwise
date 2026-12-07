package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.EnumItem;
import com.taskwise.repo.EnumItemRepository;
import com.taskwise.repo.ProjectRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.security.PermissionCode;
import com.taskwise.security.PermissionDataSource;
import java.util.ArrayList;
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
 * 属性测试:枚举项停用历史保留、删除保护与最少启用项(Property 62)。
 *
 * <p>**Validates: Requirements 24.6, 24.7, 24.8**
 */
class EnumItemDisablePropertyTest {

    private static final Operator CONFIGURER = new Operator(1L);
    private static final long PROJECT = 10L;
    private static final long ITEM_ID = 1L;
    private static final long VERSION = 3L;

    private final EnumItemRepository items = mock(EnumItemRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final EnumItemUsage usage = mock(EnumItemUsage.class);
    private final PermissionChecker permissions = new PermissionChecker(new PermissionDataSource() {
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
    private final EnumItemService service = new EnumItemService(items, projects, usage, permissions);

    @Provide
    Arbitrary<String> fields() {
        List<String> all = new ArrayList<>(EnumItemService.CUSTOMIZABLE_FIELDS);
        all.sort(String::compareTo);
        return Arbitraries.of(all);
    }

    @Provide
    Arbitrary<String> names() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(50);
    }

    private EnumItem stored(String field, String code, String name, int sortNo, boolean enabled) {
        EnumItem i = new EnumItem(PROJECT, field, code, name, sortNo);
        ReflectionTestUtils.setField(i, "enumItemId", ITEM_ID);
        i.setEnumItemEnabledFlag(enabled);
        i.setRowVersion(VERSION);
        when(items.findById(ITEM_ID)).thenReturn(Optional.of(i));
        return i;
    }

    // Feature: taskwise-core, Property 62: 枚举项的停用历史保留、删除保护与最少启用项
    @Property(tries = 100)
    void usedItemIsNeverDeletedRegardlessOfEnabledState(@ForAll("fields") String field,
            @ForAll("names") String code, @ForAll boolean enabled, @ForAll("names") String name) {
        EnumItem item = stored(field, code, name, 1, enabled);
        when(usage.isUsed(PROJECT, field, code)).thenReturn(true);
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, field)).thenReturn(5L);

        assertThatThrownBy(() -> service.delete(CONFIGURER, ITEM_ID)).isInstanceOf(ValidationFailedException.class);

        verify(items, never()).softDelete(any());
        assertThat(item.isEnumItemEnabledFlag()).isEqualTo(enabled);
        assertThat(item.getEnumItemName()).isEqualTo(name);
    }

    // Feature: taskwise-core, Property 62: 枚举项的停用历史保留、删除保护与最少启用项
    @Property(tries = 100)
    void disablingKeepsCodeNameAndOnlyAffectsEnabledFlag(@ForAll("fields") String field,
            @ForAll("names") String code, @ForAll("names") String name, @ForAll("names") String newName,
            @ForAll int sortNo, @ForAll boolean used) {
        EnumItem item = stored(field, code, name, sortNo, true);
        when(usage.isUsed(PROJECT, field, code)).thenReturn(used);
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, field)).thenReturn(2L);
        when(items.saveAndFlush(any(EnumItem.class))).thenAnswer(inv -> inv.getArgument(0));

        EnumItem result = service.update(CONFIGURER, ITEM_ID, code, name, sortNo, false, VERSION);

        assertThat(result.isEnumItemEnabledFlag()).isFalse();
        assertThat(result.getEnumItemCode()).isEqualTo(code);
        assertThat(result.getEnumItemName()).isEqualTo(name);
        assertThat(result.getEnumItemSortNo()).isEqualTo(sortNo);
        assertThat(result.getProjectId()).isEqualTo(PROJECT);
        assertThat(result.getEnumItemField()).isEqualTo(field);
        assertThat(item).isSameAs(result);
        // 停用不触发任何删除,已有数据引用的编码保持不变
        verify(items, never()).softDelete(any());
    }

    // Feature: taskwise-core, Property 62: 枚举项的停用历史保留、删除保护与最少启用项
    @Property(tries = 100)
    void disablingOrDeletingLastEnabledItemIsRejected(@ForAll("fields") String field,
            @ForAll("names") String code, @ForAll("names") String name, @ForAll boolean used) {
        EnumItem item = stored(field, code, name, 1, true);
        when(usage.isUsed(PROJECT, field, code)).thenReturn(used);
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, field)).thenReturn(1L);

        assertThatThrownBy(() -> service.update(CONFIGURER, ITEM_ID, code, name, 1, false, VERSION))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> service.delete(CONFIGURER, ITEM_ID)).isInstanceOf(ValidationFailedException.class);

        assertThat(item.isEnumItemEnabledFlag()).isTrue();
        verify(items, never()).saveAndFlush(any());
        verify(items, never()).softDelete(any());
    }
}
