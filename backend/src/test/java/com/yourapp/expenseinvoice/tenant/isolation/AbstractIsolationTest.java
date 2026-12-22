package com.yourapp.expenseinvoice.tenant.isolation;

import com.yourapp.expenseinvoice.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * One shared PostgreSQL container for the whole isolation suite (singleton pattern, so cached
 * Spring contexts never point at a stopped container).
 * Tests are intentionally NOT @Transactional: the tenant is fixed when a transaction begins,
 * so each helper call below sets the tenant first and the repository opens its own transaction.
 * If your Phase 0 base class already provides the container, swap it in here.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractIsolationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static { POSTGRES.start(); }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/test-migration");
        r.add("spring.jpa.open-in-view", () -> "false");
    }

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PlatformTransactionManager txManager;
    @Autowired protected IsolationProbeRepository probes;

    protected TransactionTemplate tx;

    @BeforeEach
    void resetDatabase() {
        TenantContext.clear();
        tx = new TransactionTemplate(txManager);
        jdbc.update("delete from isolation_probe");
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    protected <T> T inTenant(UUID tenant, Supplier<T> work) {
        return TenantContext.callAs(tenant, work);
    }

    protected void runIn(UUID tenant, Runnable work) {
        TenantContext.runAs(tenant, work);
    }

    /** Ground truth straight from JDBC (bypasses Hibernate), so assertions can't pass vacuously. */
    protected String rawLabel(UUID id) {
        return jdbc.queryForObject("select label from isolation_probe where id = ?", String.class, id);
    }

    protected int rawCount() {
        return jdbc.queryForObject("select count(*) from isolation_probe", Integer.class);
    }
}
