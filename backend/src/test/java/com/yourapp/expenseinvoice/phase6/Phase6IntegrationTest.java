package com.yourapp.expenseinvoice.phase6;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.yourapp.expenseinvoice.common.exception.ResourceNotFoundException;
import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.document.BrandingService;
import com.yourapp.expenseinvoice.document.InvoicePdfService;
import com.yourapp.expenseinvoice.invoice.InvoiceService;
import com.yourapp.expenseinvoice.invoice.PaymentMethod;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;
import com.yourapp.expenseinvoice.invoice.dto.PaymentRequest;
import com.yourapp.expenseinvoice.invoice.recurring.Frequency;
import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceRequest;
import com.yourapp.expenseinvoice.invoice.recurring.RecurringInvoiceService;
import com.yourapp.expenseinvoice.jobs.TenantJobRunner;
import com.yourapp.expenseinvoice.notification.EmailDispatcher;
import com.yourapp.expenseinvoice.notification.ReminderService;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import com.yourapp.expenseinvoice.tenant.TenantContext;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

class Phase6IntegrationTest extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired CustomerService customers;
    @Autowired InvoiceService invoices;
    @Autowired InvoicePdfService pdfs;
    @Autowired BrandingService branding;
    @Autowired EmailDispatcher dispatcher;
    @Autowired ReminderService reminders;
    @Autowired RecurringInvoiceService recurring;
    @Autowired TenantJobRunner runner;
    @MockitoBean JavaMailSender mail;

    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
    UUID a;
    UUID b;

    @BeforeEach
    void seed() {
        when(mail.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        a = tenant("alpha");
        b = tenant("beta");
    }

    @Test
    void pdfTotalsMatchDatabaseAndAreTenantScoped() throws Exception {
        UUID id = as(a, () -> invoice(customer("a@example.com"), today));
        byte[] pdf = as(a, () -> pdfs.render(id).content());

        BigDecimal total = jdbc.queryForObject("select total from invoice where id = ?", BigDecimal.class, id);
        assertThat(total).isEqualByComparingTo("1180.00");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("INR 1,180.00", "INR 1,000.00", "INR 180.00");
        }
        assertThatThrownBy(() -> as(b, () -> pdfs.render(id))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void brandingIsPerTenant() {
        TenantContext.runAs(a, () -> branding.updateAddress("1 Alpha Road"));
        assertThat(as(a, () -> branding.current().address())).isEqualTo("1 Alpha Road");
        assertThat(as(b, () -> branding.current().address())).isNull();
    }

    @Test
    void sendAndPaymentQueueMail_dispatchedOnlyInOwnTenant() {
        UUID id = as(a, () -> invoice(customer("a@example.com"), today));
        TenantContext.runAs(a, () -> {
            invoices.send(id);
            invoices.recordPayment(id, new PaymentRequest(new BigDecimal("100.00"), PaymentMethod.CASH, null, null));
        });

        TenantContext.runAs(b, dispatcher::dispatchPending);
        assertThat(statuses(a)).containsExactly("PENDING", "PENDING");

        TenantContext.runAs(a, dispatcher::dispatchPending);
        assertThat(statuses(a)).containsExactly("SENT", "SENT");
    }

    @Test
    void mailFailureKeepsInvoiceSentAndSchedulesRetry() {
        doThrow(new MailSendException("smtp down")).when(mail).send(any(MimeMessage.class));
        UUID id = as(a, () -> invoice(customer("a@example.com"), today));
        TenantContext.runAs(a, () -> invoices.send(id));
        TenantContext.runAs(a, dispatcher::dispatchPending);

        verify(mail).send(any(MimeMessage.class));
        assertThat(jdbc.queryForObject("select status from invoice where id = ?", String.class, id)).isEqualTo("SENT");
        assertThat(statuses(a)).containsExactly("PENDING");
        assertThat(jdbc.queryForObject(
                "select attempts from email_outbox where tenant_id = ?", Integer.class, a)).isEqualTo(1);
    }

    @Test
    void customerWithoutEmailIsSentWithoutMail() {
        UUID id = as(a, () -> invoice(customer(null), today));
        TenantContext.runAs(a, () -> invoices.send(id));
        assertThat(statuses(a)).isEmpty();
    }

    @Test
    void remindersRunPerTenantAndAreNotRepeated() {
        for (UUID t : List.of(a, b)) {
            TenantContext.runAs(t, () -> invoices.send(invoice(customer("c@example.com"), today)));
        }
        // a failure for tenant A must not stop tenant B
        runner.forEachActiveTenant("test", t -> {
            if (t.equals(a)) {
                throw new IllegalStateException("boom");
            }
            if (t.equals(b)) {
                reminders.queueDue(today);
                reminders.queueDue(today.plusDays(1));
            }
        });
        assertThat(reminderCount(a)).isZero();
        assertThat(reminderCount(b)).isEqualTo(1);

        TenantContext.runAs(b, () -> reminders.queueDue(today.plusDays(7)));
        assertThat(reminderCount(b)).isEqualTo(2);
    }

    @Test
    void recurringInvoicesAreGeneratedOncePerPeriodAndTenantScoped() {
        TenantContext.runAs(a, () -> recurring.create(new RecurringInvoiceRequest(customer("a@example.com"), "inr",
                null, Frequency.WEEKLY, today, null, 10, false, lines())));

        TenantContext.runAs(b, () -> recurring.generateDue(today.plusDays(14)));
        assertThat(invoiceCount(a) + invoiceCount(b)).isZero();

        TenantContext.runAs(a, () -> {
            recurring.generateDue(today.plusDays(14));
            recurring.generateDue(today.plusDays(14));
        });
        assertThat(invoiceCount(a)).isEqualTo(3);
        assertThat(invoiceCount(b)).isZero();
    }

    // ---- helpers ----

    private UUID tenant(String prefix) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tenant (id, name, subdomain, plan_id, status, created_at, updated_at, version)
                VALUES (?, ?, ?, (SELECT id FROM plan WHERE name = 'PRO'), 'ACTIVE', now(), now(), 0)
                """, id, "Tenant " + prefix, prefix + "-" + id.toString().substring(0, 8));
        return id;
    }

    private static <T> T as(UUID tenant, java.util.function.Supplier<T> work) {
        return TenantContext.callAs(tenant, work);
    }

    private UUID customer(String email) {
        return customers.create(new CustomerRequest("Acme", email, null, null)).id();
    }

    private static List<LineItemRequest> lines() {
        return List.of(new LineItemRequest("Service", new BigDecimal("2"), new BigDecimal("500"), new BigDecimal("18")));
    }

    private UUID invoice(UUID customerId, LocalDate due) {
        return invoices.create(new InvoiceRequest(customerId, due, due, "INR", null, lines(), null)).id();
    }

    private List<String> statuses(UUID tenant) {
        return jdbc.queryForList("select status from email_outbox where tenant_id = ?", String.class, tenant);
    }

    private int reminderCount(UUID tenant) {
        return jdbc.queryForObject(
                "select count(*) from email_outbox where tenant_id = ? and type = 'INVOICE_REMINDER'",
                Integer.class, tenant);
    }

    private int invoiceCount(UUID tenant) {
        return jdbc.queryForObject("select count(*) from invoice where tenant_id = ?", Integer.class, tenant);
    }
}
