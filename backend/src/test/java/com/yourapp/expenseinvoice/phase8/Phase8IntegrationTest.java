package com.yourapp.expenseinvoice.phase8;

import com.jayway.jsonpath.JsonPath;
import com.yourapp.expenseinvoice.customer.CustomerService;
import com.yourapp.expenseinvoice.customer.dto.CustomerRequest;
import com.yourapp.expenseinvoice.document.InvoicePdfService;
import com.yourapp.expenseinvoice.expense.ReceiptService;
import com.yourapp.expenseinvoice.expense.ReceiptStorage;
import com.yourapp.expenseinvoice.invoice.InvoiceService;
import com.yourapp.expenseinvoice.invoice.dto.InvoiceRequest;
import com.yourapp.expenseinvoice.invoice.dto.LineItemRequest;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import com.yourapp.expenseinvoice.tenant.TenantContext;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.cors.allowed-origins=http://localhost:5173",
        "app.expense.receipts-dir=target/phase8-receipts"})
class Phase8IntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired CustomerService customers;
    @Autowired InvoiceService invoices;
    @Autowired InvoicePdfService pdfs;
    @Autowired ReceiptService receipts;
    @Autowired ReceiptStorage storage;

    record Account(String subdomain, String email, String access, String refresh) {}

    @Test
    void refreshTokensRotate_andReuseEndsTheSession() throws Exception {
        Account a = register();
        String second = JsonPath.read(ok(refresh(a.refresh())), "$.refreshToken");
        refresh(a.refresh()).andExpect(status().isUnauthorized());   // spent
        refresh(second).andExpect(status().isUnauthorized());        // whole family revoked
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        Account a = register();
        mvc.perform(json(post("/auth/logout"), "{\"refreshToken\":\"" + a.refresh() + "\"}"))
                .andExpect(status().isNoContent());
        refresh(a.refresh()).andExpect(status().isUnauthorized());
    }

    @Test
    void roleChangeAndDisableApplyToExistingTokens() throws Exception {
        Account a = register();
        String created = ok(mvc.perform(json(post("/users"), "{\"email\":\"e@x.test\",\"password\":\""
                + PASSWORD + "\",\"role\":\"EMPLOYEE\"}").header("Authorization", a.access())));
        String id = JsonPath.read(created, "$.id");
        Account e = login(a.subdomain(), "e@x.test");

        patchUser(a, id, "{\"role\":\"MANAGER\"}").andExpect(status().is2xxSuccessful());
        mvc.perform(get("/users").header("Authorization", e.access()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_OUTDATED"));

        patchUser(a, id, "{\"enabled\":false}").andExpect(status().is2xxSuccessful());
        mvc.perform(get("/users").header("Authorization", e.access()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        refresh(e.refresh()).andExpect(status().isUnauthorized());
    }

    @Test
    void lastAdminCannotBeDisabled_andPageSizeIsCapped() throws Exception {
        Account a = register();
        String list = ok(mvc.perform(get("/users?size=5000").header("Authorization", a.access())));
        assertThat((Integer) JsonPath.read(list, "$.page.size")).isEqualTo(100);
        patchUser(a, JsonPath.read(list, "$.content[0].id"), "{\"enabled\":false}")
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void customerIsSoftDeleted_onlyByItsOwnTenant_andAuditColumnsAreFilled() throws Exception {
        Account a = register();
        Account b = register();
        String id = JsonPath.read(ok(mvc.perform(json(post("/customers"), "{\"name\":\"Soft Co\"}")
                .header("Authorization", a.access()))), "$.id");
        UUID uuid = UUID.fromString(id);
        assertThat(jdbc.queryForObject("select created_by from customer where id = ?", UUID.class, uuid)).isNotNull();

        mvc.perform(delete("/customers/" + id).header("Authorization", b.access())).andExpect(status().isNotFound());
        mvc.perform(delete("/customers/" + id).header("Authorization", a.access()))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(get("/customers/" + id).header("Authorization", a.access())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from customer where id = ? and deleted_at is not null",
                Integer.class, uuid)).isEqualTo(1);
    }

    @Test
    void failedMailCanBeRetried_onlyByItsOwnTenant() throws Exception {
        Account a = register();
        Account b = register();
        UUID mail = UUID.randomUUID();
        jdbc.update("""
                insert into email_outbox (id, tenant_id, type, reference_id, recipient, dedupe_key, status,
                                          attempts, next_attempt_at)
                values (?, ?, 'INVOICE_SENT', ?, 'c@x.test', ?, 'FAILED', 5, now())
                """, mail, tenantId(a), UUID.randomUUID(), "t:" + mail);

        assertThat(ok(mvc.perform(get("/emails").header("Authorization", b.access()))))
                .doesNotContain(mail.toString());
        mvc.perform(post("/emails/" + mail + "/retry").header("Authorization", b.access()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/emails/" + mail + "/retry").header("Authorization", a.access()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void corsHeadersCorrelationIdAndClosedMetrics() throws Exception {
        mvc.perform(options("/customers").header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/customers").header("Origin", "http://evil.test")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/customers").header("X-Correlation-Id", "abc-123"))
                .andExpect(header().string("X-Correlation-Id", "abc-123"))
                .andExpect(header().exists("Content-Security-Policy"));
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isNotFound());
    }

    @Test
    void rolledBackTransactionKeepsTheReceiptFile() throws Exception {
        String key = "phase8/" + UUID.randomUUID() + ".pdf";
        storage.store(key, new ByteArrayInputStream("%PDF".getBytes()));

        tx.executeWithoutResult(s -> {
            receipts.delete(key);
            s.setRollbackOnly();
        });
        assertThat(storage.load(key).exists()).isTrue();

        tx.executeWithoutResult(s -> receipts.delete(key));
        assertThatThrownBy(() -> storage.load(key)).hasMessageContaining(key);
    }

    @Test
    void pdfShowsTheRupeeSign() throws Exception {
        UUID tenant = tenantId(register());
        byte[] pdf = TenantContext.callAs(tenant, () -> {
            UUID customer = customers.create(new CustomerRequest("Rupee Co", null, null, null)).id();
            UUID invoice = invoices.create(new InvoiceRequest(customer, LocalDate.now(), LocalDate.now(), "INR", null,
                    List.of(new LineItemRequest("Fee \u20B9", BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO)),
                    null)).id();
            return pdfs.render(invoice).content();
        });
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("\u20B9");
        }
    }

    // ---- helpers ----

    private Account register() throws Exception {
        String sub = "h-" + UUID.randomUUID();
        String email = "admin@" + sub + ".test";
        String json = ok(mvc.perform(json(post("/auth/register-tenant"),
                "{\"companyName\":\"Hard Co\",\"subdomain\":\"" + sub + "\",\"adminEmail\":\"" + email
                        + "\",\"adminPassword\":\"" + PASSWORD + "\"}")));
        return account(sub, email, json);
    }

    private Account login(String sub, String email) throws Exception {
        String json = ok(mvc.perform(json(post("/auth/login"), "{\"subdomain\":\"" + sub + "\",\"email\":\""
                + email + "\",\"password\":\"" + PASSWORD + "\"}")));
        return account(sub, email, json);
    }

    private Account account(String sub, String email, String json) {
        return new Account(sub, email, "Bearer " + JsonPath.<String>read(json, "$.accessToken"),
                JsonPath.read(json, "$.refreshToken"));
    }

    private UUID tenantId(Account a) throws Exception {
        String json = ok(mvc.perform(get("/billing/plan").header("Authorization", a.access())));
        return UUID.fromString(JsonPath.read(json, "$.tenantId"));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(json(post("/auth/refresh"), "{\"refreshToken\":\"" + token + "\"}"));
    }

    private ResultActions patchUser(Account a, String id, String body) throws Exception {
        return mvc.perform(json(patch("/users/" + id), body).header("Authorization", a.access()));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String ok(ResultActions result) throws Exception {
        return result.andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }
}
