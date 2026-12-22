package com.yourapp.expenseinvoice.invoice.dto;

import com.yourapp.expenseinvoice.invoice.PaymentMethod;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentRequest(
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @NotNull PaymentMethod method,
        @PastOrPresent Instant paidAt,
        @Size(max = 100) String reference) {
}
