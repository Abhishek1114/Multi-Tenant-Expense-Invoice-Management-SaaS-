package com.yourapp.expenseinvoice.invoice;

import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

final class InvoiceSpecifications {
    private InvoiceSpecifications() {}

    static Specification<Invoice> withStatus(InvoiceStatus status) {
        return (root, q, cb) -> status == null ? null : cb.equal(root.get("status"), status);
    }

    static Specification<Invoice> forCustomer(UUID customerId) {
        return (root, q, cb) -> customerId == null ? null : cb.equal(root.get("customer").get("id"), customerId);
    }

    /** "Overdue" is derived here (and later in reports), never stored. */
    static Specification<Invoice> overdue(Boolean overdue, LocalDate today) {
        return (root, q, cb) -> {
            if (overdue == null) return null;
            var open = root.get("status").in(List.of(InvoiceStatus.SENT, InvoiceStatus.PARTIALLY_PAID));
            var late = cb.and(open, cb.lessThan(root.<LocalDate>get("dueDate"), today));
            return overdue ? late : cb.not(late);
        };
    }
}
