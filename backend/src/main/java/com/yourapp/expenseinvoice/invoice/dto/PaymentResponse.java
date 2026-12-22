package com.yourapp.expenseinvoice.invoice.dto;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.invoice.InvoiceStatus;
import com.yourapp.expenseinvoice.invoice.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID invoiceId, BigDecimal amount, PaymentMethod method,
                              Instant paidAt, String reference,
                              InvoiceStatus invoiceStatus, BigDecimal balanceDue) {
    public PaymentResponse {
        amount = Money.display(amount);
        balanceDue = Money.display(balanceDue);
    }
}
