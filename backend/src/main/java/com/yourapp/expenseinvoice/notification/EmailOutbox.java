package com.yourapp.expenseinvoice.notification;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "email_outbox")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailOutbox extends TenantAwareEntity {

    static final int MAX_ATTEMPTS = 5;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private EmailType type;

    @Column(name = "reference_id", nullable = false, updatable = false)
    private UUID referenceId;

    @Column(nullable = false, updatable = false, length = 254)
    private String recipient;

    @Column(name = "dedupe_key", nullable = false, updatable = false, length = 120)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmailStatus status = EmailStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    EmailOutbox(EmailType type, UUID referenceId, String recipient, String dedupeKey) {
        this.type = type;
        this.referenceId = referenceId;
        this.recipient = recipient;
        this.dedupeKey = dedupeKey;
        this.nextAttemptAt = Instant.now();
    }

    void markSent() {
        status = EmailStatus.SENT;
        sentAt = Instant.now();
        lastError = null;
    }

    void retry() {
        status = EmailStatus.PENDING;
        attempts = 0;
        lastError = null;
        nextAttemptAt = Instant.now();
    }

    void markCancelled() {
        status = EmailStatus.CANCELLED;
    }

    /** Backoff: 1, 5, 25, 125 minutes, then FAILED. attempts was already counted by the claim. */
    void markFailed(String error) {
        lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
        if (attempts >= MAX_ATTEMPTS) {
            status = EmailStatus.FAILED;
        } else {
            nextAttemptAt = Instant.now().plus(Duration.ofMinutes((long) Math.pow(5, attempts - 1)));
        }
    }
}
