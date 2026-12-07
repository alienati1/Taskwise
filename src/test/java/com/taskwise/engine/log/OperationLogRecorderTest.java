package com.taskwise.engine.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskwise.domain.OperationLog;
import com.taskwise.domain.OperationResult;
import com.taskwise.domain.OperationType;
import com.taskwise.repo.OperationLogRepository;
import com.taskwise.service.config.SystemParameterChangedEvent;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OperationLogRecorderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneOffset.UTC);
    private static final ObjectMapper M = new ObjectMapper();

    private final OperationLogRepository repo = mock(OperationLogRepository.class);
    private final List<Throwable> alerts = new ArrayList<>();
    private final OperationLogFailureAlert alert = (entry, cause) -> alerts.add(cause);

    private OperationLogEntry entry(JsonNode detail) {
        return new OperationLogEntry(1L, 2L, 3L, "Project", "POST /api/projects", OperationType.CREATE, "Project",
                10L, detail, OperationResult.SUCCESS, null, LocalDateTime.of(2024, 1, 1, 0, 0), 12L,
                "127.0.0.1", "UA", "trace-1");
    }

    @Test
    void writesAllFieldsAndMasksDetailBeforeSaving() throws Exception {
        OperationLogRecorder recorder = new OperationLogRecorder(repo, Runnable::run, CLOCK, alert);
        when(repo.save(any(OperationLog.class))).thenAnswer(i -> i.getArgument(0));

        recorder.record(entry(M.readTree("{\"request\":{\"name\":\"n\",\"password\":\"secret!\"}}")));

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(repo).save(captor.capture());
        OperationLog saved = captor.getValue();
        assertThat(saved.getType()).isEqualTo(OperationType.CREATE);
        assertThat(saved.getResult()).isEqualTo(OperationResult.SUCCESS);
        assertThat(saved.getPage()).isEqualTo("Project");
        assertThat(saved.getDurationMs()).isEqualTo(12L);
        assertThat(saved.getIp()).isEqualTo("127.0.0.1");
        assertThat(saved.getTraceId()).isEqualTo("trace-1");
        assertThat(saved.getObjectId()).isEqualTo(10L);
        assertThat(saved.getDetail().toString()).doesNotContain("secret!");
        assertThat(saved.getDetail().get("request").get("password").asText())
                .isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(alerts).isEmpty();
    }

    @Test
    void anonymousEventAllowsNullOrgProjectObjectAndUser() {
        OperationLogRecorder recorder = new OperationLogRecorder(repo, Runnable::run, CLOCK, alert);
        OperationLogEntry anon = new OperationLogEntry(null, null, null, "Auth", "POST /api/auth/login",
                OperationType.LOGIN, null, null, null, OperationResult.FAIL, "AuthenticationFailedException",
                null, 5L, "1.2.3.4", null, "t");

        recorder.record(anon);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(repo).save(captor.capture());
        OperationLog saved = captor.getValue();
        assertThat(saved.getUserId()).isNull();
        assertThat(saved.getOrgId()).isNull();
        assertThat(saved.getProjectId()).isNull();
        assertThat(saved.getObjectType()).isNull();
        assertThat(saved.getObjectId()).isNull();
        assertThat(saved.getType()).isEqualTo(OperationType.LOGIN);
        assertThat(saved.getResult()).isEqualTo(OperationResult.FAIL);
        assertThat(saved.getOperationTime()).isEqualTo(LocalDateTime.of(2024, 1, 1, 0, 0));
    }

    @Test
    void repositoryFailureRaisesAlertAndDoesNotThrow() {
        OperationLogRecorder recorder = new OperationLogRecorder(repo, Runnable::run, CLOCK, alert);
        when(repo.save(any(OperationLog.class))).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> recorder.record(entry(null))).doesNotThrowAnyException();

        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0)).hasMessage("db down");
    }

    @Test
    void rejectedExecutionRaisesAlertAndDoesNotThrow() {
        Executor rejecting = r -> {
            throw new RejectedExecutionException("queue full");
        };
        OperationLogRecorder recorder = new OperationLogRecorder(repo, rejecting, CLOCK, alert);

        assertThatCode(() -> recorder.record(entry(null))).doesNotThrowAnyException();

        assertThat(alerts).hasSize(1);
        verify(repo, never()).save(any(OperationLog.class));
    }

    @Test
    void failingAlertHookStillDoesNotAffectCaller() {
        OperationLogRecorder recorder = new OperationLogRecorder(repo, Runnable::run, CLOCK,
                (e, c) -> {
                    throw new RuntimeException("alert broken");
                });
        when(repo.save(any(OperationLog.class))).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> recorder.record(entry(null))).doesNotThrowAnyException();
    }

    @Test
    void recordReturnsWithoutWaitingForWrite() {
        List<Runnable> queued = new ArrayList<>();
        OperationLogRecorder recorder = new OperationLogRecorder(repo, queued::add, CLOCK, alert);

        recorder.record(entry(null));

        verify(repo, never()).save(any(OperationLog.class));
        assertThat(queued).hasSize(1);
    }

    @Test
    void systemParameterChangeWritesConfigLogWithBeforeAfter() {
        List<OperationLogEntry> recorded = new ArrayList<>();
        OperationLogRecorder recorder = new OperationLogRecorder(repo, Runnable::run, CLOCK, alert) {
            @Override
            public void record(OperationLogEntry entry) {
                recorded.add(entry);
            }
        };
        ConfigChangeLogListener listener = new ConfigChangeLogListener(recorder, CLOCK);

        listener.onSystemParameterChanged(new SystemParameterChangedEvent(
                9L, "NOTIFY_MAX_RETRY_COUNT", 3, 5, CLOCK.instant()));

        assertThat(recorded).hasSize(1);
        OperationLogEntry e = recorded.get(0);
        assertThat(e.type()).isEqualTo(OperationType.CONFIG);
        assertThat(e.userId()).isEqualTo(9L);
        assertThat(e.result()).isEqualTo(OperationResult.SUCCESS);
        JsonNode change = e.detail().get("changes").get(0);
        assertThat(change.get("field").asText()).isEqualTo("NOTIFY_MAX_RETRY_COUNT");
        assertThat(change.get("before").asInt()).isEqualTo(3);
        assertThat(change.get("after").asInt()).isEqualTo(5);
        assertThat(e.operationTime()).isEqualTo(LocalDateTime.of(2024, 1, 1, 0, 0));
    }

    @Test
    void collectorRecordsChangesOnlyWhileActive() {
        OperationChangeCollector.recordChange("ignored", 1, 2); // 未开启:空操作
        OperationChangeCollector.begin();
        OperationChangeCollector.recordChange("title", "a", "b");
        OperationChangeCollector.recordChange("same", 1, 1);
        OperationChangeCollector.recordChange("userPassword", "old", "new");

        var changes = OperationChangeCollector.drain();

        assertThat(changes).hasSize(2);
        assertThat(changes.get(0).get("field").asText()).isEqualTo("title");
        assertThat(changes.get(1).get("before").asText()).isEqualTo(OperationDetailSanitizer.MASK);
        assertThat(OperationChangeCollector.drain()).isEmpty();
    }
}
