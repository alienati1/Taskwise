package com.taskwise.engine.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.repo.NotifyRecordRepository;
import com.taskwise.repo.NotifyRuleChannelRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.service.config.SystemParameterService;
import com.taskwise.service.notify.NotifySecretCipher;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class NotifyDeliveryServiceTest {

    private final NotifyRecordRepository records = mock(NotifyRecordRepository.class);
    private final SystemParameterService params = mock(SystemParameterService.class);

    private static class CountingSender implements NotificationSender {
        final AtomicInteger calls = new AtomicInteger();
        final int failures;

        CountingSender(int failures) {
            this.failures = failures;
        }

        @Override
        public String channelType() {
            return "EMAIL";
        }

        @Override
        public void send(NotifyMessage message) {
            if (calls.incrementAndGet() <= failures) {
                throw new IllegalStateException("smtp down");
            }
        }
    }

    private NotifyDeliveryService service(NotificationSender sender) {
        Clock clock = Clock.fixed(Instant.parse("2025-01-01T00:00:00Z"), ZoneOffset.UTC);
        when(params.notifyMaxRetryCount()).thenReturn(2);
        when(records.save(any(NotifyRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        return new NotifyDeliveryService(records, mock(NotifyRuleChannelRepository.class),
                mock(UserRepository.class), params, new NotifySecretCipher((byte[]) null), clock,
                List.of(sender), 0);
    }

    private NotifyRecord pending() {
        NotifyRecord r = new NotifyRecord(1L, 2L, "EMAIL", "STORY", 3L, "CREATE", "s", "b");
        when(records.findById(1L)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void persistentFailureEndsFailedAfterMaxRetriesKeepingReason() {
        CountingSender sender = new CountingSender(Integer.MAX_VALUE);
        NotifyRecord r = pending();
        service(sender).deliver(1L);

        assertThat(sender.calls.get()).isEqualTo(3);
        assertThat(r.getNotifyRecordStatus()).isEqualTo("FAILED");
        assertThat(r.getNotifyRecordRetryCount()).isEqualTo(2);
        assertThat(r.getNotifyRecordErrorMsg()).contains("smtp down");
        assertThat(r.getNotifyRecordSubject()).isEqualTo("s");
        assertThat(r.getNotifyRecordBody()).isEqualTo("b");
    }

    @Test
    void recoversWithinRetryBudget() {
        CountingSender sender = new CountingSender(2);
        NotifyRecord r = pending();
        service(sender).deliver(1L);

        assertThat(sender.calls.get()).isEqualTo(3);
        assertThat(r.getNotifyRecordStatus()).isEqualTo("SENT");
        assertThat(r.getNotifyRecordSendTime()).isNotNull();
    }
}
