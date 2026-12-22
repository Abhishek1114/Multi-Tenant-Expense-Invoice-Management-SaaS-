package com.yourapp.expenseinvoice.invoice;

/**
 * DRAFT -> SENT -> PARTIALLY_PAID -> PAID, plus VOID.
 * OVERDUE is NOT a stored status: it is derived (due_date < today and SENT/PARTIALLY_PAID).
 */
public enum InvoiceStatus {
    DRAFT, SENT, PARTIALLY_PAID, PAID, VOID;

    public boolean canTransitionTo(InvoiceStatus target) {
        return switch (this) {
            case DRAFT -> target == SENT || target == VOID;
            case SENT -> target == PARTIALLY_PAID || target == PAID || target == VOID;
            case PARTIALLY_PAID -> target == PARTIALLY_PAID || target == PAID;
            case PAID, VOID -> false;
        };
    }

    public boolean acceptsPayments() {
        return this == SENT || this == PARTIALLY_PAID;
    }
}
