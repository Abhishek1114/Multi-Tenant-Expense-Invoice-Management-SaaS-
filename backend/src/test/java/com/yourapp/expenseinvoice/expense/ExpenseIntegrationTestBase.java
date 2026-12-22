package com.yourapp.expenseinvoice.expense;

import com.yourapp.expenseinvoice.support.AbstractIntegrationTest;
import com.yourapp.expenseinvoice.user.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Reuses the Phase 0 singleton Testcontainers base. Adds: the test-only Flyway location (IsolationProbe makes
 * ddl-auto=validate expect its table), a temp receipts directory and a small receipt limit for size tests.
 */
abstract class ExpenseIntegrationTestBase extends AbstractIntegrationTest {

    static final Path RECEIPTS_DIR;

    static {
        try {
            RECEIPTS_DIR = Files.createTempDirectory("receipts-test");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void expenseProps(DynamicPropertyRegistry r) {
        r.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/test-migration");
        r.add("app.expense.receipts-dir", RECEIPTS_DIR::toString);
        r.add("app.expense.max-receipt-size", () -> "64KB");
    }

    @Autowired
    protected JdbcTemplate jdbc;

    protected UUID createTenant(String subdomain) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO tenant (id, name, subdomain, plan_id, status, created_at, updated_at, version)
                VALUES (?, ?, ?, (SELECT id FROM plan WHERE name = 'PRO'), 'ACTIVE', now(), now(), 0)
                """, id, "Tenant " + subdomain, subdomain + "-" + id.toString().substring(0, 8));
        return id;
    }

    /** Inserts a user straight into app_user (schema from V2). */
    protected Actor createUser(UUID tenantId, Role role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app_user (id, tenant_id, email, password_hash, role, enabled, created_at, updated_at, version)
                VALUES (?, ?, ?, 'x', ?, true, now(), now(), 0)
                """, id, tenantId, role.name().toLowerCase() + "-" + id + "@test.local", role.name());
        return new Actor(id, role);
    }
}
