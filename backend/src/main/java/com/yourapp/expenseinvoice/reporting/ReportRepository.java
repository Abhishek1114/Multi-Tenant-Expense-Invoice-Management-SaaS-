package com.yourapp.expenseinvoice.reporting;

import com.yourapp.expenseinvoice.common.util.Money;
import com.yourapp.expenseinvoice.reporting.Reports.*;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * NATIVE SQL bypasses @TenantId. Every table AND every join must filter on :tenantId,
 * which always comes from TenantContext.require() (see params()).
 */
@Repository
@RequiredArgsConstructor
class ReportRepository {

    private static final String OPEN = " i.tenant_id = :tenantId AND i.status IN ('SENT','PARTIALLY_PAID') ";

    private final NamedParameterJdbcTemplate jdbc;

    /** managerId null = whole tenant. */
    List<SpendRow> spend(LocalDate from, LocalDate to, UUID managerId) {
        String sql = """
                SELECT to_char(e.expense_date, 'YYYY-MM') AS month, e.currency, c.id, c.name,
                       count(*) AS cnt, sum(e.amount) AS amount
                  FROM expense e
                  JOIN expense_category c ON c.tenant_id = :tenantId AND c.id = e.category_id
                 WHERE e.tenant_id = :tenantId
                   AND e.status IN ('APPROVED','REIMBURSED')
                   AND e.expense_date BETWEEN :from AND :to
                """ + team(managerId) + """
                 GROUP BY 1, e.currency, c.id, c.name
                 ORDER BY 1, e.currency, c.name
                """;
        return jdbc.query(sql, params().addValue("from", from).addValue("to", to).addValue("managerId", managerId),
                (rs, n) -> new SpendRow(rs.getString("month"), rs.getString("currency"), uuid(rs, "id"),
                        rs.getString("name"), rs.getLong("cnt"), money(rs, "amount")));
    }

    List<OutstandingTotal> outstandingTotals(LocalDate today) {
        String sql = """
                SELECT i.currency, count(*) AS cnt, sum(i.total - i.amount_paid) AS outstanding,
                       count(*) FILTER (WHERE i.due_date < :today) AS overdue_cnt,
                       coalesce(sum(i.total - i.amount_paid) FILTER (WHERE i.due_date < :today), 0) AS overdue
                  FROM invoice i
                 WHERE""" + OPEN + "GROUP BY i.currency ORDER BY i.currency";
        return jdbc.query(sql, params().addValue("today", today),
                (rs, n) -> new OutstandingTotal(rs.getString("currency"), rs.getLong("cnt"),
                        money(rs, "outstanding"), rs.getLong("overdue_cnt"), money(rs, "overdue")));
    }

    /** limit null = all rows (CSV export). */
    List<OutstandingInvoice> outstandingInvoices(LocalDate today, Integer limit, long offset) {
        String sql = """
                SELECT i.id, i.number, c.id AS customer_id, c.name, i.status, i.issue_date, i.due_date,
                       i.currency, i.total, i.amount_paid, i.total - i.amount_paid AS outstanding
                  FROM invoice i
                  JOIN customer c ON c.tenant_id = :tenantId AND c.id = i.customer_id
                 WHERE""" + OPEN + "ORDER BY i.due_date, i.number"
                + (limit == null ? "" : " LIMIT :limit OFFSET :offset");
        return jdbc.query(sql, params().addValue("limit", limit).addValue("offset", offset),
                (rs, n) -> {
                    LocalDate due = rs.getObject("due_date", LocalDate.class);
                    return new OutstandingInvoice(uuid(rs, "id"), rs.getString("number"), uuid(rs, "customer_id"),
                            rs.getString("name"), rs.getString("status"), rs.getObject("issue_date", LocalDate.class),
                            due, rs.getString("currency"), money(rs, "total"), money(rs, "amount_paid"),
                            money(rs, "outstanding"), due.isBefore(today));
                });
    }

    List<AgingRow> aging(LocalDate asOf) {
        String sql = """
                SELECT currency,
                       coalesce(sum(bal) FILTER (WHERE age <= 0), 0)              AS not_due,
                       coalesce(sum(bal) FILTER (WHERE age BETWEEN 1 AND 30), 0)  AS d30,
                       coalesce(sum(bal) FILTER (WHERE age BETWEEN 31 AND 60), 0) AS d60,
                       coalesce(sum(bal) FILTER (WHERE age BETWEEN 61 AND 90), 0) AS d90,
                       coalesce(sum(bal) FILTER (WHERE age > 90), 0)              AS over90,
                       sum(bal) AS total
                  FROM (SELECT i.currency, i.total - i.amount_paid AS bal,
                               CAST(:asOf AS date) - i.due_date AS age
                          FROM invoice i
                         WHERE i.issue_date <= :asOf AND""" + OPEN + """
                       ) open_invoice
                 GROUP BY currency
                 ORDER BY currency
                """;
        return jdbc.query(sql, params().addValue("asOf", asOf),
                (rs, n) -> new AgingRow(rs.getString("currency"), money(rs, "not_due"), money(rs, "d30"),
                        money(rs, "d60"), money(rs, "d90"), money(rs, "over90"), money(rs, "total")));
    }

    /** limit applies per currency. */
    List<TopCustomer> topCustomers(LocalDate from, LocalDate to, int limit) {
        String sql = """
                WITH totals AS (
                    SELECT i.currency, c.id, c.name, count(*) AS cnt, sum(i.subtotal) AS invoiced
                      FROM invoice i
                      JOIN customer c ON c.tenant_id = :tenantId AND c.id = i.customer_id
                     WHERE i.tenant_id = :tenantId
                       AND i.status NOT IN ('DRAFT','VOID')
                       AND i.issue_date BETWEEN :from AND :to
                     GROUP BY i.currency, c.id, c.name
                ), ranked AS (
                    SELECT totals.*, row_number() OVER (PARTITION BY currency ORDER BY invoiced DESC, name, id) AS rnk
                      FROM totals
                )
                SELECT * FROM ranked WHERE rnk <= :limit ORDER BY currency, rnk
                """;
        return jdbc.query(sql, params().addValue("from", from).addValue("to", to).addValue("limit", limit),
                (rs, n) -> new TopCustomer(rs.getString("currency"), rs.getInt("rnk"), uuid(rs, "id"),
                        rs.getString("name"), rs.getLong("cnt"), money(rs, "invoiced")));
    }

    /** Decisions in [start, end). */
    Turnaround turnaround(OffsetDateTime start, OffsetDateTime end, UUID managerId) {
        String sql = """
                SELECT count(*) AS decided,
                       count(*) FILTER (WHERE e.status IN ('APPROVED','REIMBURSED')) AS approved,
                       count(*) FILTER (WHERE e.status = 'REJECTED') AS rejected,
                       avg(EXTRACT(EPOCH FROM (e.decided_at - e.submitted_at)) / 3600) AS avg_h,
                       min(EXTRACT(EPOCH FROM (e.decided_at - e.submitted_at)) / 3600) AS min_h,
                       max(EXTRACT(EPOCH FROM (e.decided_at - e.submitted_at)) / 3600) AS max_h
                  FROM expense e
                 WHERE e.tenant_id = :tenantId
                   AND e.decided_at >= :start AND e.decided_at < :end
                """ + team(managerId);
        return jdbc.queryForObject(sql,
                params().addValue("start", start).addValue("end", end).addValue("managerId", managerId),
                (rs, n) -> new Turnaround(rs.getLong("decided"), rs.getLong("approved"), rs.getLong("rejected"),
                        money(rs, "avg_h"), money(rs, "min_h"), money(rs, "max_h")));
    }

    record MonthAmount(int month, String currency, boolean income, BigDecimal amount) {}

    List<MonthAmount> monthlyAmounts(LocalDate from, LocalDate to) {
        String sql = """
                SELECT CAST(EXTRACT(MONTH FROM i.issue_date) AS int) AS month, i.currency,
                       TRUE AS income, sum(i.subtotal) AS amount
                  FROM invoice i
                 WHERE i.tenant_id = :tenantId AND i.status NOT IN ('DRAFT','VOID')
                   AND i.issue_date BETWEEN :from AND :to
                 GROUP BY 1, i.currency
                UNION ALL
                SELECT CAST(EXTRACT(MONTH FROM e.expense_date) AS int), e.currency, FALSE, sum(e.amount)
                  FROM expense e
                 WHERE e.tenant_id = :tenantId AND e.status IN ('APPROVED','REIMBURSED')
                   AND e.expense_date BETWEEN :from AND :to
                 GROUP BY 1, e.currency
                """;
        return jdbc.query(sql, params().addValue("from", from).addValue("to", to),
                (rs, n) -> new MonthAmount(rs.getInt("month"), rs.getString("currency"),
                        rs.getBoolean("income"), money(rs, "amount")));
    }

    private static String team(UUID managerId) {
        return managerId == null ? "" : " AND e.manager_id = :managerId\n";
    }

    private static MapSqlParameterSource params() {
        return new MapSqlParameterSource("tenantId", TenantContext.require());
    }

    private static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    private static BigDecimal money(ResultSet rs, String column) throws SQLException {
        BigDecimal v = rs.getBigDecimal(column);
        return v == null ? null : Money.round(v);
    }
}
