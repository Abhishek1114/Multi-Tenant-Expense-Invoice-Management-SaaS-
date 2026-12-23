package com.yourapp.expenseinvoice.invoice.recurring;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RecurringInvoiceRequest(
        @NotNull UUID customerId,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$", message = "must be an ISO 4217 code") String currency,
        @Size(max = 2000) String notes,
        @NotNull Frequency frequency,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        @Min(0) @Max(365) int dueDays,
        boolean autoSend,
        @NotEmpty @Size(max = 200) List<@Valid LineItemRequest> lineItems) {
}
