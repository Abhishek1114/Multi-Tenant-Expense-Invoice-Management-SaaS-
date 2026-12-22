package com.yourapp.expenseinvoice.invoice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Used for create and update. There are deliberately NO amount/status/number fields:
 * totals are always computed server-side. "version" is required on update (optimistic locking), ignored on create.
 */
public record InvoiceRequest(
        @NotNull UUID customerId,
        @NotNull LocalDate issueDate,
        @NotNull LocalDate dueDate,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$", message = "must be an ISO 4217 code") String currency,
        @Size(max = 2000) String notes,
        @NotEmpty @Size(max = 200) List<@Valid LineItemRequest> lineItems,
        Long version) {
}
