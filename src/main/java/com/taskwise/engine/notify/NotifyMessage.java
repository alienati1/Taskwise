package com.taskwise.engine.notify;

/**
 * Outbound message handed to a {@link NotificationSender}. {@code webhookSecret} is the decrypted
 * secret (WEBHOOK only) and is excluded from {@link #toString()}.
 */
public record NotifyMessage(Long recordId, String channelType, Long userId, String recipientEmail,
        String subject, String body, String webhookUrl, String webhookSecret) {

    @Override
    public String toString() {
        return "NotifyMessage[recordId=" + recordId + ", channelType=" + channelType + ", userId=" + userId + "]";
    }
}
