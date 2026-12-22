package com.yourapp.expenseinvoice.reporting;

import com.yourapp.expenseinvoice.common.exception.ApiException;
import com.yourapp.expenseinvoice.common.exception.ForbiddenActionException;
import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.expense.Actor;
import com.yourapp.expenseinvoice.reporting.Reports.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private final ReportRepository repository;
    private final ReportingProperties properties;

    public List<SpendRow> spendByCategory(Actor actor, LocalDate from, LocalDate to) {
        requireRange(from, to);
        return repository.spend(from, to, teamOf(actor));
    }

    public Outstanding outstanding(int page, int size) {
        require(page >= 0, "page must be 0 or more");
        require(size >= 1 && size <= 100, "size must be between 1 and 100");
        LocalDate today = today();
        List<OutstandingTotal> totals = repository.outstandingTotals(today);
        long count = totals.stream().mapToLong(OutstandingTotal::count).sum();
        return new Outstanding(today, totals, page, size, count,
                repository.outstandingInvoices(today, size, (long) page * size));
    }

    public List<OutstandingInvoice> outstandingAll() {
        return repository.outstandingInvoices(today(), null, 0);
    }

    /** asOf only moves the age buckets and hides later invoices; balances are current. */
    public List<AgingRow> receivablesAging(LocalDate asOf) {
        return repository.aging(asOf == null ? today() : asOf);
    }

    public List<TopCustomer> topCustomers(LocalDate from, LocalDate to, int limit) {
        requireRange(from, to);
        require(limit >= 1 && limit <= 100, "limit must be between 1 and 100");
        return repository.topCustomers(from, to, limit);
    }

    public Turnaround approvalTurnaround(Actor actor, LocalDate from, LocalDate to) {
        requireRange(from, to);
        var zone = properties.zone();
        return repository.turnaround(from.atStartOfDay(zone).toOffsetDateTime(),
                to.plusDays(1).atStartOfDay(zone).toOffsetDateTime(), teamOf(actor));
    }

    /** 12 rows for every currency that has any activity in the year. */
    public List<MonthlyPl> monthlyPl(int year) {
        require(year >= 2000 && year <= 2100, "year must be between 2000 and 2100");
        Map<String, BigDecimal[][]> byCurrency = new TreeMap<>();
        for (var a : repository.monthlyAmounts(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))) {
            BigDecimal[][] months = byCurrency.computeIfAbsent(a.currency(), c -> {
                BigDecimal[][] m = new BigDecimal[12][2];
                for (BigDecimal[] row : m) Arrays.fill(row, Money.ZERO);
                return m;
            });
            months[a.month() - 1][a.income() ? 0 : 1] = a.amount();
        }
        List<MonthlyPl> result = new ArrayList<>();
        byCurrency.forEach((currency, months) -> {
            for (int i = 0; i < 12; i++) {
                result.add(new MonthlyPl("%d-%02d".formatted(year, i + 1), currency,
                        months[i][0], months[i][1], months[i][0].subtract(months[i][1])));
            }
        });
        return result;
    }

    private LocalDate today() {
        return LocalDate.now(properties.zone());
    }

    /** null = whole tenant; a manager is limited to expenses snapshotted to them. */
    private static UUID teamOf(Actor actor) {
        return switch (actor.role()) {
            case ADMIN, FINANCE -> null;
            case MANAGER -> actor.userId();
            case EMPLOYEE -> throw new ForbiddenActionException("Reports are not available to employees");
        };
    }

    private static void requireRange(LocalDate from, LocalDate to) {
        require(!from.isAfter(to), "from must not be after to");
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
        }
    }
}
