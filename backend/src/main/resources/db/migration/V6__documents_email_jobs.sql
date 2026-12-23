-- Phase 6: branding, email outbox, recurring invoices, scheduler locks.

CREATE TABLE tenant_branding (
    id                UUID PRIMARY KEY,
    tenant_id         UUID        NOT NULL REFERENCES tenant (id),
    address           VARCHAR(500),
    logo              BYTEA,
    logo_content_type VARCHAR(50),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    version           BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_tenant_branding UNIQUE (tenant_id)
);

CREATE TABLE email_outbox (
    id              UUID PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenant (id),
    type            VARCHAR(30)  NOT NULL,
    reference_id    UUID         NOT NULL,
    recipient       VARCHAR(254) NOT NULL,
    dedupe_key      VARCHAR(120) NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    attempts        INT          NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    sent_at         TIMESTAMPTZ,
    last_error      VARCHAR(500),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_email_outbox_dedupe UNIQUE (tenant_id, dedupe_key),
    CONSTRAINT ck_email_outbox_status CHECK (status IN ('PENDING','SENT','FAILED','CANCELLED'))
);
CREATE INDEX idx_email_outbox_due ON email_outbox (tenant_id, status, next_attempt_at);

CREATE TABLE recurring_invoice (
    id            UUID PRIMARY KEY,
    tenant_id     UUID        NOT NULL REFERENCES tenant (id),
    customer_id   UUID        NOT NULL,
    currency      VARCHAR(3)  NOT NULL,
    notes         TEXT,
    frequency     VARCHAR(20) NOT NULL,
    start_date    DATE        NOT NULL,
    next_run_date DATE        NOT NULL,
    end_date      DATE,
    due_days      INT         NOT NULL CHECK (due_days >= 0),
    auto_send     BOOLEAN     NOT NULL DEFAULT FALSE,
    active        BOOLEAN     NOT NULL DEFAULT TRUE,
    periods       INT         NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    version       BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_recurring_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_recurring_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customer (tenant_id, id)
);
CREATE INDEX idx_recurring_due ON recurring_invoice (tenant_id, active, next_run_date);

CREATE TABLE recurring_invoice_line (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID          NOT NULL REFERENCES tenant (id),
    recurring_invoice_id UUID          NOT NULL,
    position             INT           NOT NULL,
    description          VARCHAR(500)  NOT NULL,
    quantity             NUMERIC(19,4) NOT NULL CHECK (quantity > 0),
    unit_price           NUMERIC(19,4) NOT NULL CHECK (unit_price >= 0),
    tax_rate             NUMERIC(7,4)  NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by           UUID,
    updated_by           UUID,
    version              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT fk_recurring_line FOREIGN KEY (tenant_id, recurring_invoice_id)
        REFERENCES recurring_invoice (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_recurring_line ON recurring_invoice_line (tenant_id, recurring_invoice_id);

-- Global (not tenant data): one row per scheduled job.
CREATE TABLE shedlock (
    name       VARCHAR(64)  PRIMARY KEY,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
