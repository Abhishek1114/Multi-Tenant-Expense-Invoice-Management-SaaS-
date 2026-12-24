package com.yourapp.expenseinvoice.billing;

import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.expense.Actor;
import com.yourapp.expenseinvoice.expense.ExpenseCategoryService;
import com.yourapp.expenseinvoice.expense.ExpenseService;
import com.yourapp.expenseinvoice.expense.dto.CategoryRequest;
import com.yourapp.expenseinvoice.expense.dto.ExpenseRequest;
import com.yourapp.expenseinvoice.invoice.InvoiceService;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;
import com.yourapp.expenseinvoice.invoice.recurring.Frequency;
import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceRequest;
import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceService;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import com.yourapp.expenseinvoice.user.CreateUserRequest;
import com.yourapp.expenseinvoice.user.Role;
import com.yourapp.expenseinvoice.user.UpdateUserRequest;
import com.yourapp.expenseinvoice.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuotaIntegrationTest extends AbstractIntegrationTest {

    static final Path RECEIPTS_DIR = tempDir();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/test-migration");
        r.add("app.expense.receipts-dir", RECEIPTS_DIR::toString);
        r.add("app.expense.max-receipt-size", () -> "1MB");
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired InvoiceService invoices;
    @Autowired CustomerService customers;
    @Autowired UserService users;
    @Autowired ExpenseService expenses;
    @Autowired ExpenseCategoryService categories;
    @Autowired RecurringInvoiceService recurring;
    @Autowired BillingService billing;

    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Test
    void invoiceLimitHoldsUnderConcurrency_andOtherTenantsAreNotAffected() throws Exception {
        UUID free = tenant("FREE");
        UUID pro = tenant("PRO");
        UUID freeCustomer = customer(free);
        UUID proCustomer = customer(pro);

        List<Throwable> failures = inParallel(30, () -> as(free, () -> invoices.create(invoice(freeCustomer))));

        assertThat(failures).hasSize(10).allMatch(e -> e instanceof QuotaExceededException);
        List<String> numbers = jdbc.queryForList(
                "select number from invoice where tenant_id = ? order by number", String.class, free);
        assertThat(numbers).hasSize(20).startsWith("INV-0001").endsWith("INV-0020");
        for (int i = 0; i < 21; i++) {
            as(pro, () -> invoices.create(invoice(proCustomer)));
        }
        assertThat(as(free, () -> billing.usage()).invoicesThisMonth().used()).isEqualTo(20);
        assertThat(as(pro, () -> billing.usage()).invoicesThisMonth().used()).isEqualTo(21);
    }

    @Test
    void voidedInvoicesCount_butLastMonthsDoNot() {
        UUID free = tenant("FREE");
        UUID c = customer(free);
        for (int i = 0; i < 20; i++) {
            as(free, () -> invoices.create(invoice(c)));
        }
        jdbc.update("update invoice set status = 'VOID' where tenant_id = ?", free);
        assertThatThrownBy(() -> as(free, () -> invoices.create(invoice(c))))
                .isInstanceOf(QuotaExceededException.class);

        jdbc.update("update invoice set created_at = created_at - interval '40 days' where tenant_id = ?", free);
        as(free, () -> invoices.create(invoice(c)));
    }

    @Test
    void userLimitHoldsUnderConcurrency_andDisabledUsersDoNotCount() throws Exception {
        UUID free = tenant("FREE"); // no users yet, FREE allows 3

        List<Throwable> failures = inParallel(10, () -> as(free, () -> users.createUser(newUser())));

        assertThat(failures).hasSize(7).allMatch(e -> e instanceof QuotaExceededException);
        UUID first = jdbc.queryForObject(
                "select id from app_user where tenant_id = ? limit 1", UUID.class, free);
        as(free, () -> users.updateUser(first, new UpdateUserRequest(null, false)));
        as(free, () -> users.createUser(newUser()));
        assertThatThrownBy(() -> as(free, () -> users.updateUser(first, new UpdateUserRequest(null, true))))
                .isInstanceOf(QuotaExceededException.class);
        assertThat(jdbc.queryForObject(
                "select count(*) from app_user where tenant_id = ? and enabled", Integer.class, free)).isEqualTo(3);
    }

    @Test
    void storageLimitHoldsUnderConcurrency_perTenant() throws Exception {
        jdbc.update("""
                insert into plan (id, name, max_users, max_invoices_per_month, max_storage_mb, price,
                                  created_at, updated_at, version)
                values (gen_random_uuid(), 'TINY', 5, 5, 1, 0, now(), now(), 0)
                on conflict do nothing
                """);
        UUID tiny = tenant("TINY");
        UUID other = tenant("TINY");
        Actor employee = actor(tiny);
        UUID category = category(tiny);
        Queue<UUID> drafts = new ConcurrentLinkedQueue<>();
        for (int i = 0; i < 5; i++) {
            drafts.add(draft(tiny, employee, category));
        }

        // 400 KB each, 1 MB allowed: exactly two fit
        List<Throwable> failures = inParallel(5, () -> {
            UUID id = drafts.poll();
            return as(tiny, () -> expenses.attachReceipt(employee, id, pdf()));
        });

        assertThat(failures).hasSize(3).allMatch(e -> e instanceof QuotaExceededException);
        assertThat(as(tiny, () -> billing.usage()).storageBytes().used()).isEqualTo(2 * 400 * 1024);

        Actor otherEmployee = actor(other);
        UUID otherDraft = draft(other, otherEmployee, category(other));
        as(other, () -> expenses.attachReceipt(otherEmployee, otherDraft, pdf()));
    }

    @Test
    void recurringInvoicesWaitAtTheLimit_andCatchUpAfterUpgrade() {
        UUID free = tenant("FREE");
        UUID c = customer(free);
        for (int i = 0; i < 20; i++) {
            as(free, () -> invoices.create(invoice(c)));
        }
        as(free, () -> recurring.create(new RecurringInvoiceRequest(c, "USD", null, Frequency.MONTHLY, today,
                null, 14, false, List.of(line()))));

        TenantContext.runAs(free, () -> recurring.generateDue(today));

        assertThat(invoiceCount(free)).isEqualTo(20);
        assertThat(jdbc.queryForObject("select next_run_date from recurring_invoice where tenant_id = ?",
                LocalDate.class, free)).isEqualTo(today);

        as(free, () -> billing.changePlan("PRO", "tok_ok"));
        TenantContext.runAs(free, () -> recurring.generateDue(today));
        assertThat(invoiceCount(free)).isEqualTo(21);
    }

    @Test
    void downgradeKeepsData_reportsWhatIsOver_andBlocksNewItems() {
        UUID pro = tenant("PRO");
        for (int i = 0; i < 4; i++) {
            as(pro, () -> users.createUser(newUser()));
        }

        BillingService.UsageView after = as(pro, () -> billing.changePlan("FREE", null));

        assertThat(after.overLimit()).containsExactly("USERS");
        assertThat(after.users().used()).isEqualTo(4);
        assertThatThrownBy(() -> as(pro, () -> users.createUser(newUser())))
                .isInstanceOf(QuotaExceededException.class);
    }

    // ---- helpers ----

    private <T> T as(UUID tenant, Supplier<T> work) {
        return TenantContext.callAs(tenant, work);
    }

    /** Starts n copies at the same moment and returns what the failed ones threw. */
    private List<Throwable> inParallel(int n, Callable<?> work) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            futures.add(pool.submit(() -> {
                go.await();
                return work.call();
            }));
        }
        go.countDown();
        List<Throwable> failures = new ArrayList<>();
        for (Future<?> f : futures) {
            try {
                f.get(60, TimeUnit.SECONDS);
            } catch (ExecutionException e) {
                failures.add(e.getCause());
            } catch (TimeoutException e) {
                failures.add(e);
            }
        }
        pool.shutdown();
        return failures;
    }

    private UUID tenant(String plan) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into tenant (id, name, subdomain, plan_id, status, created_at, updated_at, version)
                values (?, ?, ?, (select id from plan where name = ?), 'ACTIVE', now(), now(), 0)
                """, id, "Quota " + plan, "quota-" + id, plan);
        return id;
    }

    private Actor actor(UUID tenant) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into app_user (id, tenant_id, email, password_hash, role, enabled, created_at, updated_at, version)
                values (?, ?, ?, 'x', 'EMPLOYEE', true, now(), now(), 0)
                """, id, tenant, id + "@test.local");
        return new Actor(id, Role.EMPLOYEE);
    }

    private CreateUserRequest newUser() {
        return new CreateUserRequest(UUID.randomUUID() + "@test.local", "Password123!", Role.EMPLOYEE);
    }

    private UUID customer(UUID tenant) {
        return as(tenant, () -> customers.create(new CustomerRequest("Acme", "acme@example.com", null, null)).id());
    }

    private static LineItemRequest line() {
        return new LineItemRequest("Consulting", BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ZERO);
    }

    private InvoiceRequest invoice(UUID customerId) {
        return new InvoiceRequest(customerId, today, today.plusDays(14), "USD", null, List.of(line()), null);
    }

    private long invoiceCount(UUID tenant) {
        return jdbc.queryForObject("select count(*) from invoice where tenant_id = ?", Long.class, tenant);
    }

    private UUID category(UUID tenant) {
        return as(tenant, () -> categories.create(new CategoryRequest("Travel", true)).id());
    }

    private UUID draft(UUID tenant, Actor owner, UUID category) {
        return as(tenant, () -> expenses.create(owner,
                new ExpenseRequest(category, new BigDecimal("10.00"), "USD", today, "Taxi")).id());
    }

    private static MockMultipartFile pdf() {
        byte[] bytes = new byte[400 * 1024];
        byte[] header = "%PDF-1.4".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(header, 0, bytes, 0, header.length);
        return new MockMultipartFile("file", "receipt.pdf", "application/pdf", bytes);
    }

    private static Path tempDir() {
        try {
            return Files.createTempDirectory("receipts-quota");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
