CREATE TABLE plan (
    id UUID PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    max_users INT NOT NULL,
    max_invoices_per_month INT NOT NULL,
    max_storage_mb INT NOT NULL,
    price NUMERIC(19,4) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0
);

INSERT INTO plan (id, name, max_users, max_invoices_per_month, max_storage_mb, price, created_at, updated_at, version) VALUES
 (gen_random_uuid(), 'FREE',       3,    20,     100,    0.0000,   now(), now(), 0),
 (gen_random_uuid(), 'PRO',        25,   500,    5000,   29.0000,  now(), now(), 0),
 (gen_random_uuid(), 'ENTERPRISE', 1000, 100000, 100000, 299.0000, now(), now(), 0);

CREATE TABLE tenant (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    subdomain VARCHAR(63) NOT NULL UNIQUE,
    plan_id UUID NOT NULL REFERENCES plan(id),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_app_user_tenant_email UNIQUE (tenant_id, email)
);
CREATE INDEX idx_app_user_tenant_id ON app_user (tenant_id);