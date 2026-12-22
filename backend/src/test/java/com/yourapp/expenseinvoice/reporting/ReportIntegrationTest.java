package com.yourapp.expenseinvoice.reporting;

import com.yourapp.expenseinvoice.auth.CurrentUser;
import com.yourapp.expenseinvoice.common.exception.ApiException;
import com.yourapp.expenseinvoice.common.exception.ForbiddenActionException;
import com.yourapp.expenseinvoice.expense.Actor;
import com.yourapp.expenseinvoice.reporting.Reports.*;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.user.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tenants A and B hold the same shape of data with different amounts (B = A x 10). */
@AutoConfigureMockMvc
class ReportIntegrationTest extends AbstractIntegrationTest {

    static final LocalDate FROM = LocalDate.of(2025, 1, 1);
    static final LocalDate TO = LocalDate.of(2025, 12, 31);
    static final LocalDate AS_OF = LocalDate.of(2025, 6, 30);

    @DynamicPropertySource
    static void flyway(DynamicPropertyRegistry r) {
        r.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/test-migration");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired ReportService reports;
    @Autowired MockMvc mvc;

    record Fixture(UUID tenant, Actor admin, Actor manager, Actor otherManager) {}

    Fixture a, b, empty;

    @BeforeEach
    void seed() {
        a = tenant(1);
        b = tenant(10);
        empty = tenant(0);
    }

    // ---- reports, each including cross-tenant isolation ----

    @Test
    void spendByCategory_isTenantAndTeamScoped() {
        assertThat(as(a, () -> reports.spendByCategory(a.admin(), FROM, TO)))
                .extracting(SpendRow::month, SpendRow::amount)
                .containsExactly(tuple("2025-03", "100.00"), tuple("2025-04", "50.00"));
        assertThat(as(b, () -> reports.spendByCategory(b.admin(), FROM, TO)))
                .extracting(SpendRow::amount).containsExactly(money("1000"), money("500"));
        assertThat(as(a, () -> reports.spendByCategory(a.manager(), FROM, TO)))
                .extracting(SpendRow::amount).containsExactly(money("100"));
        // another tenant's manager id finds nothing
        assertThat(as(a, () -> reports.spendByCategory(b.manager(), FROM, TO))).isEmpty();
        assertThat(as(empty, () -> reports.spendByCategory(empty.admin(), FROM, TO))).isEmpty();
    }

    @Test
    void outstanding_countsOnlyOpenInvoicesOfTheTenant() {
        Outstanding o = as(a, () -> reports.outstanding(0, 2));
        assertThat(o.totals()).containsExactly(new OutstandingTotal("INR", 3, money("600"), 2, money("500")));
        assertThat(o.totalElements()).isEqualTo(3);
        assertThat(o.items()).hasSize(2).allMatch(OutstandingInvoice::overdue);
        assertThat(as(a, () -> reports.outstanding(1, 2)).items()).singleElement()
                .satisfies(i -> assertThat(i.overdue()).isFalse());
        assertThat(as(b, () -> reports.outstandingAll())).extracting(OutstandingInvoice::outstanding)
                .containsExactlyInAnyOrder(money("2000"), money("3000"), money("1000"));
        assertThat(as(empty, () -> reports.outstandingAll())).isEmpty();
    }

    @Test
    void aging_bucketsByDaysPastDue() {
        // due 2025-03-01 (121 days), 2025-05-31 (30 days); the 2099 invoice is issued before asOf and not due
        assertThat(as(a, () -> reports.receivablesAging(AS_OF))).containsExactly(new AgingRow("INR",
                money("100"), money("300"), money("0"), money("0"), money("200"), money("600")));
        assertThat(as(b, () -> reports.receivablesAging(AS_OF))).extracting(AgingRow::total)
                .containsExactly(money("6000"));
        assertThat(as(a, () -> reports.receivablesAging(LocalDate.of(2024, 1, 1)))).isEmpty();
    }

    @Test
    void topCustomers_usesSubtotalAndSkipsDraftAndVoid() {
        List<TopCustomer> top = as(a, () -> reports.topCustomers(FROM, TO, 1));
        assertThat(top).singleElement().satisfies(c -> {
            assertThat(c.customer()).isEqualTo("=Big Co");
            assertThat(c.invoiced()).isEqualTo(money("500")); // 200 + 300
        });
        assertThat(as(b, () -> reports.topCustomers(FROM, TO, 10))).extracting(TopCustomer::invoiced)
                .containsExactly(money("5000"), money("1000"));
    }

    @Test
    void turnaround_isTenantAndTeamScoped() {
        assertThat(as(a, () -> reports.approvalTurnaround(a.admin(), FROM, TO))).isEqualTo(
                new Turnaround(3, 2, 1, money("24"), money("12"), money("36")));
        assertThat(as(a, () -> reports.approvalTurnaround(a.manager(), FROM, TO)).decided()).isEqualTo(2);
        assertThat(as(a, () -> reports.approvalTurnaround(b.manager(), FROM, TO)).decided()).isZero();
        assertThat(as(empty, () -> reports.approvalTurnaround(empty.admin(), FROM, TO)).averageHours()).isNull();
    }

    @Test
    void monthlyPl_netsIncomeAgainstSpend() {
        List<MonthlyPl> rows = as(a, () -> reports.monthlyPl(2025));
        assertThat(rows).hasSize(12);
        assertThat(rows.get(1)).isEqualTo(new MonthlyPl("2025-02", "INR", money("200"), money("0"), money("200")));
        assertThat(rows.get(2).net()).isEqualTo(money("-100"));
        assertThat(as(b, () -> reports.monthlyPl(2025)).get(1).income()).isEqualTo(money("2000"));
        assertThat(as(empty, () -> reports.monthlyPl(2025))).isEmpty();
    }

    // ---- rules and HTTP ----

    @Test
    void badInputAndEmployeeAreRejected() {
        assertThatThrownBy(() -> as(a, () -> reports.spendByCategory(a.admin(), TO, FROM)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> as(a, () -> reports.topCustomers(FROM, TO, 101))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> as(a, () -> reports.spendByCategory(
                new Actor(UUID.randomUUID(), Role.EMPLOYEE), FROM, TO))).isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void httpRolesTenantAndCsv() throws Exception {
        String range = "?from=2025-01-01&to=2025-12-31";
        mvc.perform(get("/reports/monthly-pl?year=2025")).andExpect(status().isUnauthorized());
        mvc.perform(get("/reports/spend-by-category" + range).with(user(a, Role.EMPLOYEE)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/reports/spend-by-category" + range).with(user(a, Role.MANAGER)))
                .andExpect(status().isOk());
        mvc.perform(get("/reports/monthly-pl?year=2025").with(user(a, Role.MANAGER)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/reports/top-customers").with(user(a, Role.FINANCE))).andExpect(status().isBadRequest());
        mvc.perform(get("/reports/receivables-aging?asOf=2025-06-30").with(user(b, Role.FINANCE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].total").value(6000.0));
        mvc.perform(get("/reports/top-customers" + range + "&format=csv").with(user(a, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(",'=Big Co,2,500.00")));
    }

    // ---- helpers ----

    <T> T as(Fixture f, Supplier<T> s) {
        return TenantContext.callAs(f.tenant(), s);
    }

    static BigDecimal money(String v) {
        return new BigDecimal(v).setScale(2);
    }

    static org.assertj.core.groups.Tuple tuple(String month, String amount) {
        return org.assertj.core.api.Assertions.tuple(month, new BigDecimal(amount));
    }

    static RequestPostProcessor user(Fixture f, Role role) {
        CurrentUser u = new CurrentUser(f.admin().userId(), f.tenant(), "x@test.local", role.name());
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    /** scale 0 creates a tenant with users but no data. */
    Fixture tenant(int scale) {
        UUID t = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tenant (id, name, subdomain, plan_id, status, created_at, updated_at, version)
                VALUES (?, 'Rpt', ?, (SELECT id FROM plan WHERE name = 'PRO'), 'ACTIVE', now(), now(), 0)
                """, t, "rpt-" + t.toString().substring(0, 13));
        Actor admin = createUser(t, Role.ADMIN);
        Actor mgr = createUser(t, Role.MANAGER);
        Actor other = createUser(t, Role.MANAGER);
        Actor emp = createUser(t, Role.EMPLOYEE);
        Fixture f = new Fixture(t, admin, mgr, other);
        if (scale == 0) return f;

        UUID big = customer(t, "=Big Co");
        UUID small = customer(t, "Small Co");
        // open: 200, 300 (400 less 100 paid) and 100 not yet due
        invoice(t, big, "SENT", "2025-02-01", "2025-03-01", 200 * scale, 0);
        invoice(t, big, "PARTIALLY_PAID", "2025-05-01", "2025-05-31", 300 * scale, 0);
        jdbc.update("UPDATE invoice SET total = total + ?, tax = ?, amount_paid = ? WHERE tenant_id = ? AND status = 'PARTIALLY_PAID'",
                100 * scale, 100 * scale, 100 * scale, t);
        invoice(t, small, "SENT", "2025-06-01", "2099-01-01", 100 * scale, 0);
        // ignored by receivables; DRAFT and VOID are ignored everywhere
        invoice(t, small, "DRAFT", "2025-02-01", "2025-03-01", 900 * scale, 0);
        invoice(t, small, "VOID", "2025-02-01", "2025-03-01", 900 * scale, 0);

        UUID category = UUID.randomUUID();
        jdbc.update("INSERT INTO expense_category (id, tenant_id, name) VALUES (?, ?, 'Travel')", category, t);
        expense(t, emp, mgr, category, "APPROVED", "2025-03-10", 100 * scale, 12);
        expense(t, emp, other, category, "REIMBURSED", "2025-04-10", 50 * scale, 36);
        expense(t, emp, mgr, category, "REJECTED", "2025-03-11", 70 * scale, 24);
        return f;
    }

    Actor createUser(UUID tenant, Role role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app_user (id, tenant_id, email, password_hash, role, enabled, created_at, updated_at, version)
                VALUES (?, ?, ?, 'x', ?, true, now(), now(), 0)
                """, id, tenant, id + "@test.local", role.name());
        return new Actor(id, role);
    }

    UUID customer(UUID tenant, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO customer (id, tenant_id, name) VALUES (?, ?, ?)", id, tenant, name);
        return id;
    }

    void invoice(UUID tenant, UUID customer, String status, String issued, String due, int amount, int paid) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO invoice (id, tenant_id, customer_id, number, status, issue_date, due_date, currency,
                                     subtotal, tax, total, amount_paid)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'INR', ?, 0, ?, ?)
                """, id, tenant, customer, id.toString().substring(0, 13), status,
                LocalDate.parse(issued), LocalDate.parse(due), amount, amount, paid);
    }

    void expense(UUID tenant, Actor by, Actor manager, UUID category, String status, String date, int amount,
                 int hours) {
        OffsetDateTime submitted = LocalDate.parse(date).atTime(9, 0)
                .atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime();
        jdbc.update("""
                INSERT INTO expense (id, tenant_id, submitted_by, category_id, amount, currency, expense_date, status,
                                     manager_id, submitted_at, decided_at)
                VALUES (?, ?, ?, ?, ?, 'INR', ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), tenant, by.userId(), category, amount, LocalDate.parse(date), status,
                manager.userId(), submitted, submitted.plusHours(hours));
    }
}
