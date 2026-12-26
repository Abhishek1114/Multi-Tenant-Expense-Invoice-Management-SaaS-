package com.yourapp.expenseinvoice.notification;

import com.yourapp.expenseinvoice.common.exception.ConflictException;
import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmailAdminService {

    public record MailView(UUID id, String type, String recipient, String status, int attempts,
                           String lastError, Instant createdAt) {}

    private final EmailOutboxRepository outbox;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public Page<MailView> list(EmailStatus status, Pageable page) {
        return outbox.findByStatus(status, page).map(EmailAdminService::view);
    }

    @Transactional
    public MailView retry(UUID id) {
        EmailOutbox mail = outbox.findById(id).orElseThrow(() -> new ResourceNotFoundException("Email", id));
        if (mail.getStatus() != EmailStatus.FAILED) {
            throw new ConflictException("Only FAILED mail can be retried");
        }
        mail.retry();
        events.publishEvent(new EmailQueuedEvent());
        return view(mail);
    }

    private static MailView view(EmailOutbox m) {
        return new MailView(m.getId(), m.getType().name(), m.getRecipient(), m.getStatus().name(),
                m.getAttempts(), m.getLastError(), m.getCreatedAt());
    }
}
