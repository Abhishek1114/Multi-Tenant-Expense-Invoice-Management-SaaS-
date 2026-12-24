package com.yourapp.expenseinvoice.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestPropertySource(properties = "app.platform.api-key=test-key")
class BillingHttpTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    record Account(String subdomain, String email, String access, String refresh, String tenantId) {}

    @Test
    void registrationIsFreeOnly() throws Exception {
        String sub = "p-" + UUID.randomUUID();
        mvc.perform(body(post("/auth/register-tenant"), Map.of("companyName", "Paid", "subdomain", sub,
                        "adminEmail", "a@" + sub + ".test", "adminPassword", PASSWORD, "planName", "PRO")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void planChangeNeedsAdminAndPayment_andStaysInsideTheTenant() throws Exception {
        Account a = register();
        Account b = register();

        mvc.perform(body(put("/billing/plan"), Map.of("planName", "PRO")).header("Authorization", a.access()))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAYMENT_DECLINED"));
        mvc.perform(body(put("/billing/plan"), Map.of("planName", "PRO", "paymentToken", "tok_ok"))
                        .header("Authorization", a.access()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("PRO"));

        mvc.perform(get("/billing/plan").header("Authorization", b.access()))
                .andExpect(jsonPath("$.plan").value("FREE"))
                .andExpect(jsonPath("$.tenantId").value(b.tenantId()));

        mvc.perform(body(post("/users"), Map.of("email", "emp@x.test", "password", PASSWORD, "role", "EMPLOYEE"))
                        .header("Authorization", b.access()))
                .andExpect(status().is2xxSuccessful());
        String employee = login(b.subdomain(), "emp@x.test");
        mvc.perform(body(put("/billing/plan"), Map.of("planName", "PRO", "paymentToken", "tok_ok"))
                        .header("Authorization", employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billing/usage").header("Authorization", employee))
                .andExpect(status().isForbidden());
    }

    @Test
    void suspensionBlocksExistingTokensLoginAndRefresh_onlyForThatTenant() throws Exception {
        Account a = register();
        Account b = register();

        mvc.perform(post("/platform/tenants/" + a.tenantId() + "/suspend")).andExpect(status().isUnauthorized());
        mvc.perform(post("/platform/tenants/" + a.tenantId() + "/suspend").header("Authorization", b.access()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/platform/tenants/" + a.tenantId() + "/suspend").header("X-Platform-Key", "test-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));

        mvc.perform(get("/billing/plan").header("Authorization", a.access()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_SUSPENDED"));
        mvc.perform(body(post("/auth/login"), Map.of("subdomain", a.subdomain(), "email", a.email(),
                        "password", PASSWORD)))
                .andExpect(status().isForbidden());
        mvc.perform(body(post("/auth/refresh"), Map.of("refreshToken", a.refresh())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billing/plan").header("Authorization", b.access())).andExpect(status().isOk());

        mvc.perform(post("/platform/tenants/" + a.tenantId() + "/activate").header("X-Platform-Key", "test-key"))
                .andExpect(status().isOk());
        mvc.perform(get("/billing/plan").header("Authorization", a.access())).andExpect(status().isOk());
    }

    // ---- helpers ----

    private Account register() throws Exception {
        String sub = "b-" + UUID.randomUUID();
        String email = "admin@" + UUID.randomUUID() + ".test";
        JsonNode tokens = read(body(post("/auth/register-tenant"), Map.of("companyName", "Billing Co",
                "subdomain", sub, "adminEmail", email, "adminPassword", PASSWORD)));
        String access = "Bearer " + tokens.get("accessToken").asText();
        String tenantId = read(get("/billing/plan").header("Authorization", access)).get("tenantId").asText();
        return new Account(sub, email, access, tokens.get("refreshToken").asText(), tenantId);
    }

    private String login(String subdomain, String email) throws Exception {
        return "Bearer " + read(body(post("/auth/login"),
                Map.of("subdomain", subdomain, "email", email, "password", PASSWORD))).get("accessToken").asText();
    }

    private JsonNode read(MockHttpServletRequestBuilder request) throws Exception {
        var response = mvc.perform(request).andExpect(status().is2xxSuccessful()).andReturn().getResponse();
        return json.readTree(response.getContentAsString());
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object value) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(value));
    }
}
