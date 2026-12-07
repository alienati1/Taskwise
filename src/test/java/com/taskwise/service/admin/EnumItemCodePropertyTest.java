package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.Optional;
import java.util.Set;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 属性测试:枚举项编码不可变与业务写入校验(Property 61)。
 *
 * <p>**Validates: Requirements 24.3, 24.4, 24.5**
 */
class EnumItemCodePropertyTest {

    private static final Operator CONFIGURER = new Operator(1L);
    private static final long PROJECT = 10L;
    private static final String FIELD = "TICKET_PRIORITY";

    @Provide
    Arbitrary<String> codes() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(10);
    }

    private static PermissionChecker configurerChecker() {
        return new PermissionChecker(new PermissionDataSource() {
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
    }

    // Feature: taskwise-core, Property 61: 枚举项编码不可变与业务写入校验
    @Property
    void changingCodeIsRejectedAndItemUnchanged(@ForAll("codes") String original,
            @ForAll("codes") String other, @ForAll("codes") String newName, @ForAll boolean enabled) {
        if (original.equals(other)) {
            return;
        }
        EnumItemRepository items = mock(EnumItemRepository.class);
        EnumItem item = new EnumItem(PROJECT, FIELD, original, "orig", 1);
        ReflectionTestUtils.setField(item, "enumItemId", 1L);
        item.setRowVersion(3L);
        when(items.findById(1L)).thenReturn(Optional.of(item));
        EnumItemService service = new EnumItemService(items, mock(ProjectRepository.class),
                mock(EnumItemUsage.class), configurerChecker());

        assertThatThrownBy(() -> service.update(CONFIGURER, 1L, other, newName, 7, enabled, 3L))
                .isInstanceOf(ValidationFailedException.class);

        assertThat(item.getEnumItemCode()).isEqualTo(original);
        assertThat(item.getEnumItemName()).isEqualTo("orig");
        assertThat(item.getEnumItemSortNo()).isEqualTo(1);
        assertThat(item.isEnumItemEnabledFlag()).isTrue();
        verify(items, never()).saveAndFlush(any());
    }

    // Feature: taskwise-core, Property 61: 枚举项编码不可变与业务写入校验
    @Property
    void businessWriteAcceptedOnlyForEnabledCodes(@ForAll("codes") String submitted,
            @ForAll("codes") String enabledCode) {
        EnumItemRepository items = mock(EnumItemRepository.class);
        when(items.existsByProjectIdAndEnumItemFieldAndEnumItemCodeAndEnumItemEnabledFlagTrue(anyLong(),
                anyString(), anyString())).thenAnswer(inv ->
                        Long.valueOf(PROJECT).equals(inv.getArgument(0)) && FIELD.equals(inv.getArgument(1))
                                && enabledCode.equals(inv.getArgument(2)));
        EnumItemValidator validator = new EnumItemValidator(items);

        String stored = "ORIGINAL_VALUE";
        String result = write(validator, stored, submitted);

        if (submitted.equals(enabledCode)) {
            assertThat(result).isEqualTo(submitted);
        } else {
            assertThat(result).isEqualTo(stored);
            assertThatThrownBy(() -> validator.requireEnabled(PROJECT, FIELD, submitted))
                    .isInstanceOf(ValidationFailedException.class);
        }
        // 其他项目、其他字段、null 码值均拒绝
        assertThatThrownBy(() -> validator.requireEnabled(PROJECT + 1, FIELD, enabledCode))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> validator.requireEnabled(PROJECT, "BUG_PRIORITY", enabledCode))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> validator.requireEnabled(PROJECT, FIELD, null))
                .isInstanceOf(ValidationFailedException.class);
    }

    /** 模拟业务写入:校验通过才覆盖字段,否则保持原值。 */
    private static String write(EnumItemValidator validator, String stored, String submitted) {
        try {
            validator.requireEnabled(PROJECT, FIELD, submitted);
            return submitted;
        } catch (ValidationFailedException e) {
            return stored;
        }
    }
}
