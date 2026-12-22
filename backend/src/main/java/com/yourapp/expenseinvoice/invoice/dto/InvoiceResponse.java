package com.yourapp.expenseinvoice.invoice.dto;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.invoice.InvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InvoiceResponse(UUID id, String number, InvoiceStatus status, UUID customerId, String customerName,
                              LocalDate issueDate, LocalDate dueDate, String currency,
                              BigDecimal subtotal, BigDecimal tax, BigDecimal total,
                              BigDecimal amountPaid, BigDecimal balanceDue, boolean overdue,
                              String notes, Long version, List<LineItemResponse> lineItems) {
    public InvoiceResponse {
        subtotal = Money.display(subtotal);
        tax = Money.display(tax);
        total = Money.display(total);
        amountPaid = Money.display(amountPaid);
        balanceDue = Money.display(balanceDue);
    }
}
