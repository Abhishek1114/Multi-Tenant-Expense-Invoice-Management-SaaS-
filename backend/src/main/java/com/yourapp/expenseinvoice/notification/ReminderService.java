package com.yourapp.expenseinvoice.notification;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.yourapp.expenseinvoice.invoice.InvoiceRepository;
import com.yourapp.expenseinvoice.invoice.InvoiceStatus;

import lombok.RequiredArgsConstructor;

/** Reminder 1 on the due date, then every 7 days, 4 in total. Missed days do not cause a burst. */
@Service
@RequiredArgsConstructor
public class ReminderService {

    static final int MAX_REMINDERS = 4;
    static final int INTERVAL_DAYS = 7;

    private final InvoiceRepository invoices;
    private final EmailOutboxService emails;

    @Transactional
    public void queueDue(LocalDate today) {
        LocalDate oldest = today.minusDays((long) MAX_REMINDERS * INTERVAL_DAYS - 1);
        invoices.findByStatusInAndDueDateBetween(
                        List.of(InvoiceStatus.SENT, InvoiceStatus.PARTIALLY_PAID), oldest, today)
                .forEach(i -> emails.reminder(i, ChronoUnit.DAYS.between(i.getDueDate(), today) / INTERVAL_DAYS + 1));
    }
}
