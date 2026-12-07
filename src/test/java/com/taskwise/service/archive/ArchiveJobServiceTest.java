package com.taskwise.service.archive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.taskwise.domain.ArchiveJobLog;
import com.taskwise.domain.ArchivePolicy;
import com.taskwise.repo.ArchiveJobLogRepository;
import com.taskwise.repo.ArchivePolicyRepository;
import com.taskwise.repo.OperationLogArchiveRepository;
import com.taskwise.service.archive.ArchiveJobService.Outcome;
import com.taskwise.service.archive.ArchiveJobService.Result;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

class ArchiveJobServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-06-01T02:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.of(2024, 6, 1, 2, 0);

    private final ArchiveJobLogRepository jobLogs = mock(ArchiveJobLogRepository.class);
    private final ArchivePolicyRepository policies = mock(ArchivePolicyRepository.class);
    private final ArchiveBatchMover mover = mock(ArchiveBatchMover.class);
    private final ArchiveJobService service = new ArchiveJobService(jobLogs, policies, mover, CLOCK);

    private void startableJob() {
        when(jobLogs.save(any(ArchiveJobLog.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void movesBatchesUntilEmptyUsingDefaultNinetyDaysAndFinishesSuccess() {
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.empty());
        startableJob();
        when(mover.moveBatch(eq(1L), any())).thenReturn(1000, 1000, 250, 0);

        Result r = service.run(1L);

        assertThat(r.outcome()).isEqualTo(Outcome.SUCCESS);
        assertThat(r.movedCount()).isEqualTo(2250);
        verify(mover).moveBatch(1L, NOW.minusDays(90));
        verify(jobLogs).finish(any(), eq(ArchiveJobLog.Status.SUCCESS), eq(NOW), eq(2250L), eq(null));
    }

    @Test
    void usesPolicyHotDays() {
        ArchivePolicy p = new ArchivePolicy(1L);
        p.setHotDays(30);
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.of(p));
        startableJob();
        when(mover.moveBatch(eq(1L), any())).thenReturn(0);

        service.run(1L);

        verify(mover).moveBatch(1L, NOW.minusDays(30));
    }

    @Test
    void failedBatchMarksJobFailKeepsEarlierCountAndStops() {
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.empty());
        startableJob();
        when(mover.moveBatch(eq(1L), any())).thenReturn(1000).thenThrow(new IllegalStateException("boom"));

        Result r = service.run(1L);

        assertThat(r.outcome()).isEqualTo(Outcome.FAIL);
        assertThat(r.movedCount()).isEqualTo(1000);
        verify(jobLogs).finish(any(), eq(ArchiveJobLog.Status.FAIL), eq(NOW), eq(1000L),
                org.mockito.ArgumentMatchers.contains("boom"));
        verify(mover, org.mockito.Mockito.times(2)).moveBatch(eq(1L), any());
    }

    @Test
    void doesNotStartWhenOrgAlreadyRunning() {
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.empty());
        when(jobLogs.existsByOrgIdAndStatus(1L, ArchiveJobLog.Status.RUNNING)).thenReturn(true);

        Result r = service.run(1L);

        assertThat(r.outcome()).isEqualTo(Outcome.SKIPPED_RUNNING);
        verify(jobLogs, never()).save(any(ArchiveJobLog.class));
        verify(jobLogs, never()).finish(any(), any(), any(), anyLong(), any());
        verify(mover, never()).moveBatch(any(), any());
    }

    @Test
    void uniqueIndexConflictOnStartIsTreatedAsAlreadyRunning() {
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.empty());
        when(jobLogs.save(any(ArchiveJobLog.class))).thenThrow(new DataIntegrityViolationException("uk"));

        assertThat(service.run(1L).outcome()).isEqualTo(Outcome.SKIPPED_RUNNING);
        verify(mover, never()).moveBatch(any(), any());
    }

    @Test
    void disabledPolicySkips() {
        ArchivePolicy p = new ArchivePolicy(1L);
        p.setEnabled(false);
        when(policies.findByOrgId(1L)).thenReturn(java.util.Optional.of(p));

        assertThat(service.run(1L).outcome()).isEqualTo(Outcome.SKIPPED_DISABLED);
        verify(jobLogs, never()).save(any(ArchiveJobLog.class));
    }

    // ---- ArchiveBatchMover:先写归档表,再删热表;不一致则抛出(事务回滚) ----

    private final OperationLogArchiveRepository archive = mock(OperationLogArchiveRepository.class);
    private final ArchiveBatchMover realMover = new ArchiveBatchMover(archive);

    @Test
    void moverCopiesBeforeDeletingAndReturnsBatchSize() {
        List<Long> ids = LongStream.rangeClosed(1, 1000).boxed().collect(Collectors.toList());
        when(archive.findIdsToArchive(1L, NOW, ArchiveBatchMover.BATCH_SIZE)).thenReturn(ids);
        when(archive.copyFromHot(ids)).thenReturn(1000);
        when(archive.deleteHotByIds(ids)).thenReturn(1000);

        assertThat(realMover.moveBatch(1L, NOW)).isEqualTo(1000);

        InOrder order = inOrder(archive);
        order.verify(archive).copyFromHot(ids);
        order.verify(archive).deleteHotByIds(ids);
    }

    @Test
    void moverReturnsZeroWhenNothingToArchive() {
        when(archive.findIdsToArchive(1L, NOW, ArchiveBatchMover.BATCH_SIZE)).thenReturn(List.of());

        assertThat(realMover.moveBatch(1L, NOW)).isZero();
        verify(archive, never()).copyFromHot(anyList());
        verify(archive, never()).deleteHotByIds(anyList());
    }

    @Test
    void moverThrowsWhenDeleteCountMismatchesSoBatchRollsBack() {
        List<Long> ids = List.of(1L, 2L, 3L);
        when(archive.findIdsToArchive(anyLong(), any(), anyInt())).thenReturn(ids);
        when(archive.deleteHotByIds(ids)).thenReturn(2);

        assertThatThrownBy(() -> realMover.moveBatch(1L, NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void moverDoesNotDeleteWhenCopyFails() {
        List<Long> ids = List.of(1L, 2L);
        when(archive.findIdsToArchive(anyLong(), any(), anyInt())).thenReturn(ids);
        when(archive.copyFromHot(ids)).thenThrow(new DataIntegrityViolationException("copy failed"));

        assertThatThrownBy(() -> realMover.moveBatch(1L, NOW)).isInstanceOf(DataIntegrityViolationException.class);
        verify(archive, never()).deleteHotByIds(anyList());
    }
}
