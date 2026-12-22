package com.yourapp.expenseinvoice.reporting;

import com.yourapp.expenseinvoice.auth.CurrentUser;
import com.yourapp.expenseinvoice.common.exception.ApiException;
import com.yourapp.expenseinvoice.expense.Actors;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

/** ADMIN and FINANCE by default; spend and turnaround also allow MANAGER (own team). Add ?format=csv to export. */
@RestController
@RequestMapping("/reports")
@PreAuthorize("hasAnyRole('ADMIN','FINANCE')")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService service;

    @GetMapping("/spend-by-category")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE','MANAGER')")
    public ResponseEntity<?> spend(@AuthenticationPrincipal CurrentUser user,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(defaultValue = "json") String format) {
        var rows = service.spendByCategory(Actors.of(user), from, to);
        return respond(format, "spend-by-category", rows, () -> Csv.write(
                List.of("month", "currency", "categoryId", "category", "count", "amount"), rows,
                r -> List.of(r.month(), r.currency(), r.categoryId(), r.category(), r.count(), r.amount())));
    }

    /** JSON is paged; CSV exports every open invoice. */
    @GetMapping("/outstanding-invoices")
    public ResponseEntity<?> outstanding(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(defaultValue = "json") String format) {
        if ("csv".equals(format)) {
            return respond(format, "outstanding-invoices", null, () -> Csv.write(
                    List.of("number", "customer", "status", "issueDate", "dueDate", "currency", "total",
                            "amountPaid", "outstanding", "overdue"),
                    service.outstandingAll(),
                    r -> List.of(r.number(), r.customer(), r.status(), r.issueDate(), r.dueDate(), r.currency(),
                            r.total(), r.amountPaid(), r.outstanding(), r.overdue())));
        }
        return respond(format, "outstanding-invoices", service.outstanding(page, size), null);
    }

    @GetMapping("/receivables-aging")
    public ResponseEntity<?> aging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
            @RequestParam(defaultValue = "json") String format) {
        var rows = service.receivablesAging(asOf);
        return respond(format, "receivables-aging", rows, () -> Csv.write(
                List.of("currency", "notDue", "days1To30", "days31To60", "days61To90", "days90Plus", "total"), rows,
                r -> List.of(r.currency(), r.notDue(), r.days1To30(), r.days31To60(), r.days61To90(),
                        r.days90Plus(), r.total())));
    }

    @GetMapping("/top-customers")
    public ResponseEntity<?> topCustomers(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(defaultValue = "10") int limit,
                                          @RequestParam(defaultValue = "json") String format) {
        var rows = service.topCustomers(from, to, limit);
        return respond(format, "top-customers", rows, () -> Csv.write(
                List.of("currency", "rank", "customerId", "customer", "invoiceCount", "invoiced"), rows,
                r -> List.of(r.currency(), r.rank(), r.customerId(), r.customer(), r.invoiceCount(), r.invoiced())));
    }

    @GetMapping("/approval-turnaround")
    @PreAuthorize("hasAnyRole('ADMIN','FINANCE','MANAGER')")
    public ResponseEntity<?> turnaround(@AuthenticationPrincipal CurrentUser user,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(defaultValue = "json") String format) {
        var t = service.approvalTurnaround(Actors.of(user), from, to);
        return respond(format, "approval-turnaround", t, () -> Csv.write(
                List.of("decided", "approved", "rejected", "averageHours", "minHours", "maxHours"), List.of(t),
                // Arrays.asList: the hour columns are null when nothing was decided
                r -> java.util.Arrays.asList(r.decided(), r.approved(), r.rejected(), r.averageHours(),
                        r.minHours(), r.maxHours())));
    }

    @GetMapping("/monthly-pl")
    public ResponseEntity<?> monthlyPl(@RequestParam int year,
                                       @RequestParam(defaultValue = "json") String format) {
        var rows = service.monthlyPl(year);
        return respond(format, "monthly-pl", rows, () -> Csv.write(
                List.of("month", "currency", "income", "expenses", "net"), rows,
                r -> List.of(r.month(), r.currency(), r.income(), r.expenses(), r.net())));
    }

    private static ResponseEntity<?> respond(String format, String name, Object json, Supplier<String> csv) {
        return switch (format) {
            case "json" -> ResponseEntity.ok(json);
            case "csv" -> ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(name + ".csv").build().toString())
                    .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                    .body(csv.get());
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "format must be json or csv");
        };
    }
}
