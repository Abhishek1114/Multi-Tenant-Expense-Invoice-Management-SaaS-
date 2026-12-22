package com.yourapp.expenseinvoice.expense.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** No status / submitter / tenant / receipt fields: those are never taken from the client. */
public record ExpenseRequest(
        @NotNull UUID categoryId,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$", message = "must be an ISO 4217 code") String currency,
        @NotNull @PastOrPresent LocalDate expenseDate,
        @Size(max = 1000) String description) {
}
