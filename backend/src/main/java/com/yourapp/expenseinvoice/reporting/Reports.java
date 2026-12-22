package com.yourapp.expenseinvoice.reporting;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Report rows (DTO projections). Money is scale 2 and never converted between currencies. */
public final class Reports {

    private Reports() {}

    public record SpendRow(String month, String currency, UUID categoryId, String category,
                           long count, BigDecimal amount) {}

    public record OutstandingTotal(String currency, long count, BigDecimal outstanding,
                                   long overdueCount, BigDecimal overdue) {}

    public record OutstandingInvoice(UUID invoiceId, String number, UUID customerId, String customer,
                                     String status, LocalDate issueDate, LocalDate dueDate, String currency,
                                     BigDecimal total, BigDecimal amountPaid, BigDecimal outstanding,
                                     boolean overdue) {}

    public record Outstanding(LocalDate today, List<OutstandingTotal> totals, int page, int size,
                              long totalElements, List<OutstandingInvoice> items) {}

    public record AgingRow(String currency, BigDecimal notDue, BigDecimal days1To30, BigDecimal days31To60,
                           BigDecimal days61To90, BigDecimal days90Plus, BigDecimal total) {}

    public record TopCustomer(String currency, int rank, UUID customerId, String customer,
                              long invoiceCount, BigDecimal invoiced) {}

    /** Hours are null when nothing was decided in the range. */
    public record Turnaround(long decided, long approved, long rejected,
                             BigDecimal averageHours, BigDecimal minHours, BigDecimal maxHours) {}

    public record MonthlyPl(String month, String currency, BigDecimal income, BigDecimal expenses,
                            BigDecimal net) {}
}
