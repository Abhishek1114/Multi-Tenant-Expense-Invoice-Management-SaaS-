package com.yourapp.expenseinvoice.invoice;

import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

/** Reuses the Phase 0 singleton Testcontainers base (profile "test", shared Postgres 16). */
abstract class InvoiceIntegrationTestBase extends AbstractIntegrationTest {

    @Autowired
    protected JdbcTemplate jdbc;
    
    @DynamicPropertySource
    static void flywayWithTestMigrations(DynamicPropertyRegistry r) {
        r.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/test-migration");
    }

    /** Inserts a tenant on the seeded PRO plan (V2 seeds FREE/PRO/ENTERPRISE; PRO so Phase 7 quotas won't bite). */
    protected UUID createTenant(String subdomain) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tenant (id, name, subdomain, plan_id, status, created_at, updated_at, version)
                VALUES (?, ?, ?, (SELECT id FROM plan WHERE name = 'PRO'), 'ACTIVE', now(), now(), 0)
                """, id, "Tenant " + subdomain, subdomain + "-" + id.toString().substring(0, 8));
        return id;
    }
}
