package com.yourapp.expenseinvoice.tenant.isolation;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end acceptance: "Tenant A requesting Tenant B's record by valid ID gets 404", plus
 * regression coverage for the pre-auth flows (register / login / refresh) that now set the
 * tenant explicitly.
 *
 * ADAPT: the JSON field names in register()/login() and the shape of GET /users
 * ($[0].id) are guesses; align them with your Phase 1 DTOs / AuthFlowIntegrationTest.
 */
@AutoConfigureMockMvc
class UserIsolationHttpTest extends AbstractIsolationTest {

    static final String PASSWORD = "Passw0rd!Passw0rd";

    @Autowired MockMvc mvc;

    record Registered(String subdomain, String email, String accessToken, String refreshToken) {}

    private Registered register() throws Exception {
        String sub = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String email = "admin@" + sub + ".test";
        String body = """
            {"companyName":"%s Corp","subdomain":"%s","adminEmail":"%s","adminPassword":"%s"}
            """.formatted(sub, sub, email, PASSWORD);
        String json = mvc.perform(post("/auth/register-tenant").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
        return new Registered(sub, email, JsonPath.read(json, "$.accessToken"), JsonPath.read(json, "$.refreshToken"));
    }

    private String usersJson(String token) throws Exception {
        return mvc.perform(get("/users").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void userListsAreTenantScoped() throws Exception {
        Registered a = register();
        Registered b = register();
        assertThat(usersJson(a.accessToken())).contains(a.email()).doesNotContain(b.email());
        assertThat(usersJson(b.accessToken())).contains(b.email()).doesNotContain(a.email());
    }

    @Test
    void patchingAnotherTenantsUserByValidIdReturns404() throws Exception {
        Registered a = register();
        Registered b = register();
        String bUserId = JsonPath.read(usersJson(b.accessToken()), "$.content[0].id");

        mvc.perform(patch("/users/" + bUserId)
                .header("Authorization", "Bearer " + a.accessToken())
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
            .andExpect(status().isNotFound());

        // B's user is untouched
        mvc.perform(get("/users").header("Authorization", "Bearer " + b.accessToken())).andExpect(status().isOk());
    }

    @Test
    void loginStillWorksWithExplicitTenantContext() throws Exception {
        Registered a = register();
        String body = """
            {"subdomain":"%s","email":"%s","password":"%s"}""".formatted(a.subdomain(), a.email(), PASSWORD);
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
    }

    @Test
    void refreshStillWorksAndYieldsAUsableToken() throws Exception {
        Registered a = register();
        String json = mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + a.refreshToken() + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String newAccess = JsonPath.read(json, "$.accessToken");
        assertThat(usersJson(newAccess)).contains(a.email());
    }
}
