package com.taskwise.engine.notify;

import org.springframework.stereotype.Component;

/** IN_APP needs no transport: the record itself is the inbox entry, so sending only marks it sent. */
@Component
public class InAppSender implements NotificationSender {

    @Override
    public String channelType() {
        return "IN_APP";
    }

    @Override
    public void send(NotifyMessage message) {
        // nothing to do
    }
}
