package com.yourapp.expenseinvoice.notification;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.mail.internet.MimeMessage;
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
    private final JavaMailSender sender;
    private final TransactionTemplate tx;

    @Value("${app.mail.from:no-reply@expense-saas.local}")
    private String from;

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
                send(mail.get());
                tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markSent());
            } else {
                tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markCancelled());
            }
        } catch (Exception e) {
            log.warn("Email {} failed: {}", id, e.getMessage());
            tx.executeWithoutResult(s -> outbox.findById(id).orElseThrow().markFailed(e.getMessage()));
        }
    }

    private void send(EmailComposer.Mail mail) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper =
                new MimeMessageHelper(message, mail.attachment() != null, StandardCharsets.UTF_8.name());
        helper.setFrom(from);
        helper.setTo(mail.to());
        helper.setSubject(mail.subject());
        helper.setText(mail.html(), true);
        if (mail.attachment() != null) {
            helper.addAttachment(mail.attachment().filename(),
                    new ByteArrayResource(mail.attachment().content()), "application/pdf");
        }
        sender.send(message);
    }
}
