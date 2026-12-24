package com.yourapp.expenseinvoice.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class RateLimitHttpTest extends AbstractIntegrationTest {

    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.rate-limit.enabled", () -> "true");
        r.add("app.rate-limit.redis-url", () -> "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        r.add("app.rate-limit.per-minute.FREE", () -> "3");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void limitIsPerTenant() throws Exception {
        String a = register();
        String b = register();

        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/billing/plan").header("Authorization", a)).andExpect(status().isOk());
        }
        mvc.perform(get("/billing/plan").header("Authorization", a))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));

        mvc.perform(get("/billing/plan").header("Authorization", b))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Remaining", "2"));
    }

    private String register() throws Exception {
        String sub = "r-" + UUID.randomUUID();
        var body = Map.of("companyName", "Rate Co", "subdomain", sub,
                "adminEmail", "admin@" + sub + ".test", "adminPassword", "Password123!");
        String response = mvc.perform(post("/auth/register-tenant")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(response).get("accessToken").asText();
    }
}
