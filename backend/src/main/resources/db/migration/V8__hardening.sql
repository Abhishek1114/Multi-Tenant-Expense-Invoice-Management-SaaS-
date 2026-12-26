-- Phase 8: rotating refresh tokens (hashes only) and soft delete for customers and categories.
CREATE TABLE refresh_token (
    id         UUID        PRIMARY KEY,
    tenant_id  UUID        NOT NULL REFERENCES tenant (id),
    user_id    UUID        NOT NULL,
    family_id  UUID        NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by UUID,
    updated_by UUID,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_refresh_token_hash UNIQUE (tenant_id, token_hash),
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (tenant_id, user_id)
        REFERENCES app_user (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_refresh_token_family ON refresh_token (tenant_id, family_id);
CREATE INDEX idx_refresh_token_user ON refresh_token (tenant_id, user_id);

ALTER TABLE customer ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE expense_category ADD COLUMN deleted_at TIMESTAMPTZ;

-- A deleted category must not block reusing its name.
DROP INDEX uq_expense_category_name;
CREATE UNIQUE INDEX uq_expense_category_name ON expense_category (tenant_id, lower(name))
    WHERE deleted_at IS NULL;
