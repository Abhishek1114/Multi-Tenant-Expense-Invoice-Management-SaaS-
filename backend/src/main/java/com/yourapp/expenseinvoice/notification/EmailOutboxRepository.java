package com.yourapp.expenseinvoice.notification;

import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, UUID> {

    boolean existsByDedupeKey(String dedupeKey);

    Page<EmailOutbox> findByStatus(EmailStatus status, Pageable page);

    @Query("""
            select e.id from EmailOutbox e
            where e.status = :status and e.nextAttemptAt <= :now
            order by e.nextAttemptAt
            """)
    List<UUID> findDue(@Param("status") EmailStatus status, @Param("now") Instant now, Pageable page);

    /** Atomic claim: returns 1 for exactly one caller. The lease hides the row while it is being sent. */
    @Modifying
    @Query("""
            update EmailOutbox e set e.attempts = e.attempts + 1, e.nextAttemptAt = :lease
            where e.id = :id and e.status = :status and e.nextAttemptAt <= :now
            """)
    int claim(@Param("id") UUID id, @Param("status") EmailStatus status,
              @Param("now") Instant now, @Param("lease") Instant lease);
}
