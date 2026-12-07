package com.taskwise.engine.notify;

/**
 * Channel sender abstraction. Implementations throw an exception on failure; the delivery service
 * turns that into retries and eventually FAILED.
 */
public interface NotificationSender {

    /** EMAIL, IN_APP or WEBHOOK. */
    String channelType();

    void send(NotifyMessage message) throws Exception;
}
