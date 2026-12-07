package com.taskwise.engine.notify;

import com.taskwise.domain.NotifyRecord;
import com.taskwise.domain.NotifyRuleChannel;
import com.taskwise.engine.notify.NotifyRetryStateMachine.State;
import com.taskwise.repo.NotifyRecordRepository;
import com.taskwise.repo.NotifyRuleChannelRepository;
import com.taskwise.repo.UserRepository;
import com.taskwise.service.config.SystemParameterService;
import com.taskwise.service.notify.NotifySecretCipher;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Sends one persisted notification, retrying failures up to NOTIFY_MAX_RETRY_COUNT and then marking
 * it FAILED with the reason. Never throws: a delivery problem must not affect the business action
 * that triggered the notification. Sending runs outside any DB transaction; each state change is
 * saved on its own.
 */
@Service
public class NotifyDeliveryService {

    private static final Logger LOG = LoggerFactory.getLogger(NotifyDeliveryService.class);

    private final NotifyRecordRepository recordRepository;
    private final NotifyRuleChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final SystemParameterService parameters;
    private final NotifySecretCipher cipher;
    private final Clock clock;
    private final long backoffMillis;
    private final Map<String, NotificationSender> senders = new HashMap<>();

    @Autowired
    public NotifyDeliveryService(NotifyRecordRepository recordRepository,
            NotifyRuleChannelRepository channelRepository, UserRepository userRepository,
            SystemParameterService parameters, NotifySecretCipher cipher, Clock clock,
            List<NotificationSender> senderList,
            @Value("${taskwise.notify.retry-backoff-ms:1000}") long backoffMillis) {
        this.recordRepository = recordRepository;
        this.channelRepository = channelRepository;
        this.userRepository = userRepository;
        this.parameters = parameters;
        this.cipher = cipher;
        this.clock = clock;
        this.backoffMillis = Math.max(0, backoffMillis);
        for (NotificationSender s : senderList) {
            senders.put(s.channelType(), s);
        }
    }

    public void deliver(Long recordId) {
        try {
            Optional<NotifyRecord> loaded = recordRepository.findById(recordId);
            if (loaded.isEmpty()) {
                return;
            }
            NotifyRecord record = loaded.get();
            int maxRetry = parameters.notifyMaxRetryCount();
            while (NotifyRecord.STATUS_PENDING.equals(record.getNotifyRecordStatus())) {
                State current = new State(record.getNotifyRecordStatus(), record.getNotifyRecordRetryCount(),
                        record.getNotifyRecordErrorMsg());
                State next;
                try {
                    send(record);
                    next = NotifyRetryStateMachine.onSuccess(current);
                } catch (Exception e) {
                    LOG.warn("notify record {} send failed: {}", recordId, e.toString());
                    next = NotifyRetryStateMachine.onFailure(current, maxRetry, describe(e));
                }
                record.applyDelivery(next.status(), next.retryCount(), next.errorMsg(), LocalDateTime.now(clock));
                record = recordRepository.save(record);
                if (next.pending()) {
                    pause();
                }
            }
        } catch (Throwable t) {
            LOG.error("notify delivery for record {} aborted", recordId, t);
        }
    }

    private void send(NotifyRecord record) throws Exception {
        NotificationSender sender = senders.get(record.getNotifyChannelType());
        if (sender == null) {
            throw new IllegalStateException("no sender for channel " + record.getNotifyChannelType());
        }
        String email = null;
        String url = null;
        String secret = null;
        if (NotifyRecord.CHANNEL_EMAIL.equals(record.getNotifyChannelType()) && record.getUserId() != null) {
            email = userRepository.findById(record.getUserId()).map(u -> u.getUserEmail()).orElse(null);
        } else if (NotifyRecord.CHANNEL_WEBHOOK.equals(record.getNotifyChannelType())) {
            NotifyRuleChannel channel = channelRepository.findByNotifyRuleId(record.getNotifyRuleId()).stream()
                    .filter(c -> NotifyRecord.CHANNEL_WEBHOOK.equals(c.getNotifyChannelType()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("webhook channel no longer configured"));
            url = channel.getNotifyWebhookUrl();
            if (channel.getNotifyWebhookSecret() != null && !channel.getNotifyWebhookSecret().isBlank()) {
                secret = cipher.decrypt(channel.getNotifyWebhookSecret());
            }
        }
        sender.send(new NotifyMessage(record.getNotifyRecordId(), record.getNotifyChannelType(),
                record.getUserId(), email, record.getNotifyRecordSubject(), record.getNotifyRecordBody(), url,
                secret));
    }

    private void pause() {
        if (backoffMillis <= 0) {
            return;
        }
        try {
            Thread.sleep(backoffMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String describe(Exception e) {
        String msg = e.getMessage();
        return e.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : ": " + msg);
    }
}
