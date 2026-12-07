package com.taskwise.engine.notify;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for {@link NotifyDomainEvent} after the business transaction commits (or immediately when
 * published outside a transaction) and hands it to the engine on the dedicated notify executor.
 */
@Component
public class NotifyDomainEventListener {

    private final NotificationEngine engine;

    public NotifyDomainEventListener(NotificationEngine engine) {
        this.engine = engine;
    }

    @Async(NotifyAsyncConfig.EXECUTOR_BEAN)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotifyDomainEvent(NotifyDomainEvent event) {
        engine.onDomainEvent(event);
    }
}
