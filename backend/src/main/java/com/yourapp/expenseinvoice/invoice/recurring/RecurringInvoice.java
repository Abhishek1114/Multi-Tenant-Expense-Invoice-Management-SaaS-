package com.yourapp.expenseinvoice.invoice.recurring;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.yourapp.expenseinvoice.common.entity.TenantAwareEntity;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recurring_invoice")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecurringInvoice extends TenantAwareEntity {

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(nullable = false, length = 3)
    private String currency;

    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Frequency frequency;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "next_run_date", nullable = false)
    private LocalDate nextRunDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "due_days", nullable = false)
    private int dueDays;

    @Column(name = "auto_send", nullable = false)
    private boolean autoSend;

    @Column(nullable = false)
    private boolean active = true;

    /** Number of periods already handled (generated or skipped). */
    @Column(nullable = false)
    private int periods;

    @OneToMany(mappedBy = "recurringInvoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<RecurringInvoiceLine> lines = new ArrayList<>();

    RecurringInvoice(RecurringInvoiceRequest r) {
        this.customerId = r.customerId();
        this.currency = r.currency().toUpperCase(java.util.Locale.ROOT);
        this.notes = r.notes();
        this.frequency = r.frequency();
        this.startDate = r.startDate();
        this.nextRunDate = r.startDate();
        this.endDate = r.endDate();
        this.dueDays = r.dueDays();
        this.autoSend = r.autoSend();
        int position = 1;
        for (LineItemRequest l : r.lineItems()) {
            lines.add(new RecurringInvoiceLine(this, position++, l));
        }
    }

    boolean isDue(LocalDate today) {
        return active && !nextRunDate.isAfter(today) && (endDate == null || !nextRunDate.isAfter(endDate));
    }

    InvoiceRequest nextInvoice() {
        return new InvoiceRequest(customerId, nextRunDate, nextRunDate.plusDays(dueDays), currency, notes,
                lines.stream().map(l -> new LineItemRequest(
                        l.getDescription(), l.getQuantity(), l.getUnitPrice(), l.getTaxRate())).toList(),
                null);
    }

    void advance() {
        nextRunDate = frequency.occurrence(startDate, ++periods);
        if (endDate != null && nextRunDate.isAfter(endDate)) {
            active = false;
        }
    }

    void pause() {
        active = false;
    }

    /** Periods missed while paused are skipped, not back-filled. */
    void resume(LocalDate today) {
        while (nextRunDate.isBefore(today)) {
            nextRunDate = frequency.occurrence(startDate, ++periods);
        }
        active = endDate == null || !nextRunDate.isAfter(endDate);
    }
}
