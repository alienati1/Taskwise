package com.taskwise.engine.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default EMAIL sender: no SMTP dependency is configured yet, so it only logs. It rejects messages
 * without a recipient address so that such records end up FAILED with a clear reason. Replace this
 * bean with a JavaMailSender based implementation when mail is configured.
 */
@Component
public class LoggingEmailSender implements NotificationSender {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingEmailSender.class);

    @Override
    public String channelType() {
        return "EMAIL";
    }

    @Override
    public void send(NotifyMessage message) {
        if (message.recipientEmail() == null || message.recipientEmail().isBlank()) {
            throw new IllegalStateException("recipient has no email address");
        }
        LOG.info("[fake-email] record={} to={} subject={}", message.recordId(), message.recipientEmail(),
                message.subject());
    }
}
