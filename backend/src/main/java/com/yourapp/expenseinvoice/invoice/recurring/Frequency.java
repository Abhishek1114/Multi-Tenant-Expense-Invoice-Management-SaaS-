package com.yourapp.expenseinvoice.invoice.recurring;

import java.time.LocalDate;

public enum Frequency {
    WEEKLY, MONTHLY, QUARTERLY, YEARLY;

    /** Always counted from the start date, so 31 Jan gives 28 Feb and then 31 Mar again. */
    public LocalDate occurrence(LocalDate start, int index) {
        return switch (this) {
            case WEEKLY -> start.plusWeeks(index);
            case MONTHLY -> start.plusMonths(index);
            case QUARTERLY -> start.plusMonths(3L * index);
            case YEARLY -> start.plusYears(index);
        };
    }
}
