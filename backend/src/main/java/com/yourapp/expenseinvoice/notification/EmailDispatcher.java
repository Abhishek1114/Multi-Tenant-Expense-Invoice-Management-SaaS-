package com.yourapp.expenseinvoice.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends the CURRENT tenant's due mail. No @Transactional here on purpose: SMTP runs outside any
 * transaction, and the caller sets the tenant before each transaction starts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailDispatcher {

    private final EmailOutboxRepository outbox;
    private final EmailComposer composer;
    private final EmailSender sender;
    private final TransactionTemplate tx;

    public void dispatchPending() {
        List<UUID> due = tx.execute(s ->
                outbox.findDue(EmailStatus.PENDING, Instant.now(), PageRequest.of(0, 50)));
        due.forEach(this::dispatch);
    }

    private void dispatch(UUID id) {
        Instant now = Instant.now();
        Integer claimed = tx.execute(s ->
                outbox.claim(id, EmailStatus.PENDING, now, now.plus(Duration.ofMinutes(5))));
        if (claimed == null || claimed != 1) {
            return;
        }
        try {
            Optional<EmailComposer.Mail> mail = tx.execute(s -> composer.compose(outbox.findById(id).orElseThrow()));
            if (mail.isPresent()) {
                sender.send(mail.get());
                tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markSent());
            } else {
                tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markCancelled());
            }
        } catch (Exception e) {
            log.warn("Email {} failed: {}", id, e.getMessage());
            tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markFailed(e.getMessage()));
        }
    }
}
