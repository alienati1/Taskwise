package com.taskwise.service.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.DuplicateKeyException;
import com.taskwise.common.exception.PermissionDeniedException;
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
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class EnumItemServiceTest {

    private static final Operator CONFIGURER = new Operator(1L);
    private static final Operator OTHER = new Operator(2L);
    private static final long PROJECT = 10L;
    private static final String FIELD = "TICKET_PRIORITY";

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
            return userId == 1L && projectId == PROJECT ? Set.of(PermissionCode.PROJECT_CONFIG) : Set.of();
        }
    });
    private final EnumItemService service = new EnumItemService(items, projects, usage, permissions);
    private final EnumItemValidator validator = new EnumItemValidator(items);

    private static EnumItem item(long id, String field, String code, boolean enabled) {
        EnumItem i = new EnumItem(PROJECT, field, code, "name", 1);
        ReflectionTestUtils.setField(i, "enumItemId", id);
        i.setEnumItemEnabledFlag(enabled);
        i.setRowVersion(3L);
        return i;
    }

    @Test
    void createsItemInCustomizableField() {
        when(projects.existsById(PROJECT)).thenReturn(true);
        when(items.findByProjectIdAndEnumItemFieldAndEnumItemCode(PROJECT, FIELD, "P9")).thenReturn(Optional.empty());
        when(items.saveAndFlush(any(EnumItem.class))).thenAnswer(inv -> inv.getArgument(0));

        EnumItem created = service.create(CONFIGURER, PROJECT, FIELD, "P9", "最低", 9);

        assertThat(created.getEnumItemCode()).isEqualTo("P9");
        assertThat(created.isEnumItemEnabledFlag()).isTrue();
    }

    @Test
    void rejectsFixedEnumField() {
        for (String fixed : new String[] {"USER_TYPE", "TEST_CASE_RUN_RESULT", "RACI_ROLE", "STATUS_CATEGORY"}) {
            assertThatThrownBy(() -> service.create(CONFIGURER, PROJECT, fixed, "X", "x", 1))
                    .isInstanceOf(ValidationFailedException.class);
        }
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDuplicateCode() {
        when(projects.existsById(PROJECT)).thenReturn(true);
        when(items.findByProjectIdAndEnumItemFieldAndEnumItemCode(PROJECT, FIELD, "P0"))
                .thenReturn(Optional.of(item(1L, FIELD, "P0", true)));

        assertThatThrownBy(() -> service.create(CONFIGURER, PROJECT, FIELD, "P0", "x", 1))
                .isInstanceOf(DuplicateKeyException.class);
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    void rejectsWithoutProjectConfigPermission() {
        assertThatThrownBy(() -> service.create(OTHER, PROJECT, FIELD, "P9", "x", 1))
                .isInstanceOf(PermissionDeniedException.class);
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    void rejectsCodeChange() {
        when(items.findById(1L)).thenReturn(Optional.of(item(1L, FIELD, "P0", true)));

        assertThatThrownBy(() -> service.update(CONFIGURER, 1L, "P1", "n", 1, true, 3L))
                .isInstanceOf(ValidationFailedException.class);
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    void updatesNameSortAndAllowsSameCode() {
        EnumItem existing = item(1L, FIELD, "P0", true);
        when(items.findById(1L)).thenReturn(Optional.of(existing));
        when(items.saveAndFlush(any(EnumItem.class))).thenAnswer(inv -> inv.getArgument(0));

        EnumItem updated = service.update(CONFIGURER, 1L, "P0", "新名称", 5, true, 3L);

        assertThat(updated.getEnumItemName()).isEqualTo("新名称");
        assertThat(updated.getEnumItemSortNo()).isEqualTo(5);
    }

    @Test
    void rejectsDisablingLastEnabledItem() {
        EnumItem existing = item(1L, FIELD, "P0", true);
        when(items.findById(1L)).thenReturn(Optional.of(existing));
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, FIELD)).thenReturn(1L);

        assertThatThrownBy(() -> service.update(CONFIGURER, 1L, "P0", "n", 1, false, 3L))
                .isInstanceOf(ValidationFailedException.class);
        assertThat(existing.isEnumItemEnabledFlag()).isTrue();
        verify(items, never()).saveAndFlush(any());
    }

    @Test
    void disablesWhenAnotherEnabledItemRemains() {
        EnumItem existing = item(1L, FIELD, "P0", true);
        when(items.findById(1L)).thenReturn(Optional.of(existing));
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, FIELD)).thenReturn(2L);
        when(items.saveAndFlush(any(EnumItem.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.update(CONFIGURER, 1L, "P0", "n", 1, false, 3L).isEnumItemEnabledFlag()).isFalse();
    }

    @Test
    void rejectsStaleVersion() {
        when(items.findById(1L)).thenReturn(Optional.of(item(1L, FIELD, "P0", true)));

        assertThatThrownBy(() -> service.update(CONFIGURER, 1L, "P0", "n", 1, true, 2L))
                .isInstanceOf(com.taskwise.common.exception.OptimisticLockConflictException.class);
    }

    @Test
    void rejectsDeletingUsedItem() {
        when(items.findById(1L)).thenReturn(Optional.of(item(1L, FIELD, "P0", true)));
        when(usage.isUsed(PROJECT, FIELD, "P0")).thenReturn(true);

        assertThatThrownBy(() -> service.delete(CONFIGURER, 1L)).isInstanceOf(ValidationFailedException.class);
        verify(items, never()).softDelete(any());
    }

    @Test
    void deletesUnusedItem() {
        EnumItem existing = item(1L, FIELD, "P0", true);
        when(items.findById(1L)).thenReturn(Optional.of(existing));
        when(usage.isUsed(PROJECT, FIELD, "P0")).thenReturn(false);
        when(items.countByProjectIdAndEnumItemFieldAndEnumItemEnabledFlagTrue(PROJECT, FIELD)).thenReturn(2L);
        when(items.softDelete(existing)).thenReturn(existing);

        service.delete(CONFIGURER, 1L);

        verify(items).softDelete(existing);
    }

    @Test
    void validatorAcceptsEnabledAndRejectsOthers() {
        when(items.existsByProjectIdAndEnumItemFieldAndEnumItemCodeAndEnumItemEnabledFlagTrue(PROJECT, FIELD, "P0"))
                .thenReturn(true);

        validator.requireEnabled(PROJECT, FIELD, "P0");
        assertThatThrownBy(() -> validator.requireEnabled(PROJECT, FIELD, "NOPE"))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> validator.requireEnabled(PROJECT, FIELD, null))
                .isInstanceOf(ValidationFailedException.class);
    }
}
