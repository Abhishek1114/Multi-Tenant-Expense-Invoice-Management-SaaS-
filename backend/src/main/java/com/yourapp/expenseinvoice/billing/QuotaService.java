package com.yourapp.expenseinvoice.billing;

import com.yourapp.expenseinvoice.reporting.ReportingProperties;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Plan limits and usage. Usage is counted from the real rows, so it cannot drift.
 *
 * Each check first locks the tenant row and holds it until the caller commits, so parallel requests of
 * ONE tenant are checked one after another. FOR NO KEY UPDATE does not block the foreign-key checks of
 * ordinary inserts. Native SQL bypasses @TenantId, so tenant_id is always passed explicitly.
 */
@Service
@RequiredArgsConstructor
public class QuotaService {

    private static final long MB = 1024L * 1024L;

    public record Limits(String plan, int maxUsers, int maxInvoicesPerMonth, int maxStorageMb) {
        public long maxStorageBytes() {
            return maxStorageMb * MB;
        }
    }

    private final JdbcTemplate jdbc;
    private final ReportingProperties reporting;

    @Transactional(propagation = Propagation.MANDATORY)
    public void checkNewUser() {
        UUID tenant = TenantContext.require();
        Limits limits = lockAndRead(tenant);
        if (activeUsers(tenant) >= limits.maxUsers()) {
            throw new QuotaExceededException("The " + limits.plan() + " plan allows "
                    + limits.maxUsers() + " active users");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void checkNewInvoice() {
        UUID tenant = TenantContext.require();
        Limits limits = lockAndRead(tenant);
        if (invoicesIn(tenant, currentMonth()) >= limits.maxInvoicesPerMonth()) {
            throw new QuotaExceededException("The " + limits.plan() + " plan allows "
                    + limits.maxInvoicesPerMonth() + " invoices per month");
        }
    }

    /** Replacing a file frees the old bytes. Shrinking is always allowed, even when already over the limit. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkStorage(long addedBytes, long freedBytes) {
        UUID tenant = TenantContext.require();
        Limits limits = lockAndRead(tenant);
        if (addedBytes > freedBytes
                && storageBytes(tenant) - freedBytes + addedBytes > limits.maxStorageBytes()) {
            throw new QuotaExceededException("The " + limits.plan() + " plan allows "
                    + limits.maxStorageMb() + " MB of storage");
        }
    }

    /** Serialises changes that must see each other (held until commit). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockTenant() {
        jdbc.queryForObject("select id from tenant where id = ? for no key update", UUID.class,
                TenantContext.require());
    }

    public Limits limits(UUID tenant) {
        return jdbc.queryForObject("""
                select p.name, p.max_users, p.max_invoices_per_month, p.max_storage_mb
                from tenant t join plan p on p.id = t.plan_id
                where t.id = ?
                """, (rs, i) -> new Limits(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)), tenant);
    }

    public long activeUsers(UUID tenant) {
        return jdbc.queryForObject(
                "select count(*) from app_user where tenant_id = ? and enabled", Long.class, tenant);
    }

    /** Every invoice created in the month counts, whatever its status now. */
    public long invoicesIn(UUID tenant, YearMonth month) {
        var from = month.atDay(1).atStartOfDay(reporting.zone()).toInstant().atOffset(ZoneOffset.UTC);
        var to = month.plusMonths(1).atDay(1).atStartOfDay(reporting.zone()).toInstant().atOffset(ZoneOffset.UTC);
        return jdbc.queryForObject(
                "select count(*) from invoice where tenant_id = ? and created_at >= ? and created_at < ?",
                Long.class, tenant, from, to);
    }

    public long storageBytes(UUID tenant) {
        return jdbc.queryForObject("""
                select (select coalesce(sum(receipt_size), 0) from expense where tenant_id = ?)
                     + (select coalesce(sum(octet_length(logo)), 0) from tenant_branding where tenant_id = ?)
                """, Long.class, tenant, tenant);
    }

    public YearMonth currentMonth() {
        return YearMonth.now(reporting.zone());
    }

    private Limits lockAndRead(UUID tenant) {
        // Two statements on purpose: a plan change committed while we wait must be seen by the second one.
        jdbc.queryForObject("select id from tenant where id = ? for no key update", UUID.class, tenant);
        return limits(tenant);
    }
}
