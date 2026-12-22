-- TEST-ONLY table (loaded only via spring.flyway.locations in tests). Never ships to prod.
CREATE TABLE isolation_probe (
    id        UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    label     VARCHAR(100) NOT NULL,
    -- stands in for the FK to tenant(id) that real tenant tables have: rejects the NO_TENANT sentinel
    CONSTRAINT chk_probe_real_tenant CHECK (tenant_id <> '00000000-0000-0000-0000-000000000000')
);
CREATE INDEX idx_isolation_probe_tenant ON isolation_probe (tenant_id);
