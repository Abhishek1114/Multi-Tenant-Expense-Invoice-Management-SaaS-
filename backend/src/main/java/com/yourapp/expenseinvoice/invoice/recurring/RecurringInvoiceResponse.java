package com.yourapp.expenseinvoice.invoice.recurring;

import java.time.LocalDate;
import java.util.UUID;

public record RecurringInvoiceResponse(UUID id, UUID customerId, String currency, Frequency frequency,
                                       LocalDate startDate, LocalDate nextRunDate, LocalDate endDate,
                                       int dueDays, boolean autoSend, boolean active) {
    static RecurringInvoiceResponse of(RecurringInvoice r) {
        return new RecurringInvoiceResponse(r.getId(), r.getCustomerId(), r.getCurrency(), r.getFrequency(),
                r.getStartDate(), r.getNextRunDate(), r.getEndDate(), r.getDueDays(), r.isAutoSend(), r.isActive());
    }
}
