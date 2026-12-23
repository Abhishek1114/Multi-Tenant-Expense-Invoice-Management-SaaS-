package com.yourapp.expenseinvoice.invoice;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

    @Query("select i from Invoice i left join fetch i.lineItems where i.id = :id")
    Optional<Invoice> findWithLines(@Param("id") UUID id);

    /** Row lock for payments / state changes so two payments cannot both pass the balance check. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByCustomer_Id(UUID customerId);

    @EntityGraph(attributePaths = "customer")
    java.util.List<Invoice> findByStatusInAndDueDateBetween(
            java.util.Collection<InvoiceStatus> statuses, java.time.LocalDate from, java.time.LocalDate to);

    @Override
    @EntityGraph(attributePaths = "customer")
    Page<Invoice> findAll(org.springframework.data.jpa.domain.Specification<Invoice> spec, Pageable pageable);
}
