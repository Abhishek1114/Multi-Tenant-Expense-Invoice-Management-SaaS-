package com.yourapp.expenseinvoice.notification;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.yourapp.expenseinvoice.expense.Expense;
import com.yourapp.expenseinvoice.invoice.Invoice;
import com.yourapp.expenseinvoice.invoice.Payment;
import com.yourapp.expenseinvoice.user.AppUserRepository;

import lombok.RequiredArgsConstructor;

/** Queues mail inside the caller's transaction, so a rollback also removes the mail. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class EmailOutboxService {

    private final EmailOutboxRepository outbox;
    private final AppUserRepository users;
    private final ApplicationEventPublisher events;

    public void invoiceSent(Invoice i) {
        queue(EmailType.INVOICE_SENT, i.getId(), i.getCustomer().getEmail(), "INVOICE_SENT:" + i.getId());
    }

    public void paymentReceived(Payment p) {
        queue(EmailType.PAYMENT_RECEIVED, p.getId(), p.getInvoice().getCustomer().getEmail(), "PAYMENT:" + p.getId());
    }

    public void reminder(Invoice i, long number) {
        queue(EmailType.INVOICE_REMINDER, i.getId(), i.getCustomer().getEmail(),
                "REMINDER:" + i.getId() + ":" + number);
    }

    public void expenseDecided(Expense e) {
        users.findById(e.getSubmittedBy()).ifPresent(u ->
                queue(EmailType.EXPENSE_DECISION, e.getId(), u.getEmail(), "EXPENSE:" + e.getId()));
    }

    private void queue(EmailType type, UUID referenceId, String recipient, String dedupeKey) {
        if (recipient == null || recipient.isBlank() || outbox.existsByDedupeKey(dedupeKey)) {
            return;
        }
        outbox.save(new EmailOutbox(type, referenceId, recipient, dedupeKey));
        events.publishEvent(new EmailQueuedEvent());
    }
}
