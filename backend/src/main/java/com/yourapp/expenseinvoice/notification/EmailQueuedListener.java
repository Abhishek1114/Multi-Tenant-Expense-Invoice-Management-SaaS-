package com.yourapp.expenseinvoice.notification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;

/**
 * Sends right after commit on the tenant-aware executor (the tenant travels with the task).
 * If this never runs (crash, full queue), the scheduled dispatcher picks the row up.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.mail.immediate", havingValue = "true", matchIfMissing = true)
class EmailQueuedListener {

    private final EmailDispatcher dispatcher;

    @Async("tenantAwareExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueued(EmailQueuedEvent event) {
        dispatcher.dispatchPending();
    }
}
