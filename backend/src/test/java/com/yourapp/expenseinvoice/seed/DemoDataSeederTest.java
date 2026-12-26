package com.yourapp.expenseinvoice.seed;

import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = {"app.seed.enabled=true", "app.seed.password=DemoPass123!"})
class DemoDataSeederTest extends AbstractIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void seedsTwoSeparateTenants() {
        assertThat(count("app_user", "demo-acme")).isEqualTo(4);
        assertThat(count("invoice", "demo-acme")).isEqualTo(2);
        assertThat(count("expense", "demo-acme")).isEqualTo(2);
        assertThat(count("app_user", "demo-globex")).isEqualTo(3);
        assertThat(count("invoice", "demo-globex")).isEqualTo(1);
        assertThat(count("expense", "demo-globex")).isZero();
    }

    private int count(String table, String subdomain) {
        return jdbc.queryForObject("select count(*) from " + table
                + " x join tenant t on t.id = x.tenant_id where t.subdomain = ?", Integer.class, subdomain);
    }
}
