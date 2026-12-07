package com.taskwise.service.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.common.exception.PermissionDeniedException;
import com.taskwise.common.exception.ValidationFailedException;
import com.taskwise.domain.ArchivePolicy;
import com.taskwise.engine.log.OperationLogRecorder;
import com.taskwise.repo.ArchivePolicyRepository;
import com.taskwise.repo.OrgRepository;
import com.taskwise.security.Operator;
import com.taskwise.security.PermissionChecker;
import com.taskwise.service.archive.ArchivePolicyService.PolicyView;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ArchivePolicyServiceTest {

    private final ArchivePolicyRepository policies = mock(ArchivePolicyRepository.class);
    private final OrgRepository orgs = mock(OrgRepository.class);
    private final PermissionChecker permissions = mock(PermissionChecker.class);
    private final OperationLogRecorder recorder = mock(OperationLogRecorder.class);
    private final ArchivePolicyService service = new ArchivePolicyService(policies, orgs, permissions, recorder);
    private final Operator admin = new Operator(7L);

    @Test
    void getReturnsDefaultNinetyWhenNoPolicySaved() {
        when(policies.findByOrgId(1L)).thenReturn(Optional.empty());

        PolicyView v = service.get(1L);

        assertThat(v.hotDays()).isEqualTo(90);
        assertThat(v.enabled()).isTrue();
    }

    @Test
    void nonAdminIsRejectedWithoutWriting() {
        doThrow(new PermissionDeniedException("权限不足", "USER_ADMIN")).when(permissions).requireOrgAdmin(admin);

        assertThatThrownBy(() -> service.update(admin, 1L, 30, null, null))
                .isInstanceOf(PermissionDeniedException.class);
        verify(policies, never()).save(any());
        verify(recorder, never()).recordConfigChange(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void outOfRangeValuesAreRejectedWithoutWriting() {
        for (Integer bad : new Integer[] {null, 0, -1, 3651}) {
            assertThatThrownBy(() -> service.update(admin, 1L, bad, null, null))
                    .isInstanceOf(ValidationFailedException.class);
        }
        verify(policies, never()).save(any());
    }

    @Test
    void boundaryValuesAreAcceptedAndCreateMissingPolicyAndLogConfigChange() {
        when(orgs.existsById(1L)).thenReturn(true);
        when(policies.findByOrgId(1L)).thenReturn(Optional.empty());
        when(policies.save(any(ArchivePolicy.class))).thenAnswer(i -> i.getArgument(0));

        PolicyView v = service.update(admin, 1L, 3650, null, null);

        assertThat(v.hotDays()).isEqualTo(3650);
        verify(recorder).recordConfigChange(eq(7L), eq(1L), any(), any(), eq("ARCHIVE_POLICY"), any(),
                eq("ARCHIVE_HOT_DAYS"), eq(90), eq(3650));
    }

    @Test
    void unchangedValueWritesNoConfigLog() {
        ArchivePolicy p = new ArchivePolicy(1L);
        p.setRowVersion(2L);
        when(orgs.existsById(1L)).thenReturn(true);
        when(policies.findByOrgId(1L)).thenReturn(Optional.of(p));
        when(policies.save(any(ArchivePolicy.class))).thenAnswer(i -> i.getArgument(0));

        service.update(admin, 1L, 90, null, 2L);

        verify(recorder, never()).recordConfigChange(anyLong(), anyLong(), any(), any(), any(), any(), any(),
                any(), any());
    }
}
