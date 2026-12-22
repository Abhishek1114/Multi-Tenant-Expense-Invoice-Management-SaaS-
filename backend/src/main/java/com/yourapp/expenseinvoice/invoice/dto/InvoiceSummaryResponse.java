package com.yourapp.expenseinvoice.invoice.dto;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.invoice.InvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** List view: no line items, so listing never triggers N+1 loads. */
public record InvoiceSummaryResponse(UUID id, String number, InvoiceStatus status, UUID customerId, String customerName,
                                     LocalDate issueDate, LocalDate dueDate, String currency,
                                     BigDecimal total, BigDecimal amountPaid, BigDecimal balanceDue, boolean overdue) {
    public InvoiceSummaryResponse {
        total = Money.display(total);
        amountPaid = Money.display(amountPaid);
        balanceDue = Money.display(balanceDue);
    }
}
