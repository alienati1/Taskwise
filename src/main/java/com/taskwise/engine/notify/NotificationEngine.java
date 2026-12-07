package com.taskwise.engine.notify;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Notification_Engine entry point: creates records for a domain event and delivers them. Never
 * throws, so a notification problem cannot affect the business action.
 */
@Service
public class NotificationEngine {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationEngine.class);

    private final NotifyRecordCreator creator;
    private final NotifyDeliveryService delivery;

    public NotificationEngine(NotifyRecordCreator creator, NotifyDeliveryService delivery) {
        this.creator = creator;
        this.delivery = delivery;
    }

    public void onDomainEvent(NotifyDomainEvent event) {
        List<Long> ids;
        try {
            ids = creator.createRecords(event);
        } catch (Throwable t) {
            LOG.error("failed to create notify records for {}", event, t);
            return;
        }
        for (Long id : ids) {
            delivery.deliver(id);
        }
    }
}
