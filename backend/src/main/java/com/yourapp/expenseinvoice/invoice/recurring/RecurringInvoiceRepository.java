package com.yourapp.expenseinvoice.invoice.recurring;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface RecurringInvoiceRepository extends JpaRepository<RecurringInvoice, UUID> {

    @Query("select r.id from RecurringInvoice r where r.active = true and r.nextRunDate <= :today")
    List<UUID> findDueIds(@Param("today") LocalDate today);

    boolean existsByCustomerId(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecurringInvoice r where r.id = :id")
    Optional<RecurringInvoice> findByIdForUpdate(@Param("id") UUID id);
}
