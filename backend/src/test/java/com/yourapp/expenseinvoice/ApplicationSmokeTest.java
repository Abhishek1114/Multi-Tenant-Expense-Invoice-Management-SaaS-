package com.yourapp.expenseinvoice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;

class ApplicationSmokeTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayBaselineMigrationWasApplied() {
        String value = jdbc.queryForObject(
            "SELECT info_value FROM app_info WHERE info_key = 'schema_baseline'", String.class);
        assertThat(value).isEqualTo("phase-0");
    }

    @Test
    void healthEndpointIsUp() {
        ResponseEntity<String> res = rest.getForEntity("/actuator/health", String.class);
        assertThat(res.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(res.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void unauthenticatedRequestToProtectedPathIs401() {
        ResponseEntity<String> res = rest.getForEntity("/api/v1/anything", String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(401);
    }
}
