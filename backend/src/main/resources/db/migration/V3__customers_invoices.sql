-- Phase 3: customers, invoices, line items, payments, per-tenant sequences.
-- Renumber the version prefix if V3 is already taken in your project.
-- Money columns are NUMERIC(19,4); computed money amounts are rounded to 2 dp (HALF_UP) by the application.

CREATE TABLE customer (
    id              UUID PRIMARY KEY,
    tenant_id       UUID         NOT NULL REFERENCES tenant (id),
    name            VARCHAR(200) NOT NULL,
    email           VARCHAR(254),
    billing_address TEXT,
    tax_id          VARCHAR(64),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_customer_tenant_id UNIQUE (tenant_id, id)
);
CREATE INDEX idx_customer_tenant_name ON customer (tenant_id, name);

CREATE TABLE tenant_sequence (
    id            UUID PRIMARY KEY,
    tenant_id     UUID        NOT NULL REFERENCES tenant (id),
    sequence_name VARCHAR(64) NOT NULL,
    next_value    BIGINT      NOT NULL CHECK (next_value >= 1),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    version       BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_tenant_sequence UNIQUE (tenant_id, sequence_name)
);

CREATE TABLE invoice (
    id          UUID PRIMARY KEY,
    tenant_id   UUID          NOT NULL REFERENCES tenant (id),
    customer_id UUID          NOT NULL,
    number      VARCHAR(32)   NOT NULL,
    status      VARCHAR(20)   NOT NULL,
    issue_date  DATE          NOT NULL,
    due_date    DATE          NOT NULL,
    currency    VARCHAR(3)    NOT NULL,
    subtotal    NUMERIC(19,4) NOT NULL,
    tax         NUMERIC(19,4) NOT NULL,
    total       NUMERIC(19,4) NOT NULL,
    amount_paid NUMERIC(19,4) NOT NULL DEFAULT 0,
    notes       TEXT,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    version     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_invoice_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_invoice_tenant_number UNIQUE (tenant_id, number),
    -- composite FK: an invoice can only point at a customer of the SAME tenant
    CONSTRAINT fk_invoice_customer FOREIGN KEY (tenant_id, customer_id) REFERENCES customer (tenant_id, id),
    CONSTRAINT ck_invoice_status CHECK (status IN ('DRAFT','SENT','PARTIALLY_PAID','PAID','VOID')),
    CONSTRAINT ck_invoice_dates CHECK (due_date >= issue_date),
    CONSTRAINT ck_invoice_amounts CHECK (subtotal >= 0 AND tax >= 0 AND total >= 0
                                         AND amount_paid >= 0 AND amount_paid <= total)
);
CREATE INDEX idx_invoice_tenant_status_due ON invoice (tenant_id, status, due_date);
CREATE INDEX idx_invoice_tenant_customer ON invoice (tenant_id, customer_id);
CREATE INDEX idx_invoice_tenant_issue ON invoice (tenant_id, issue_date);

CREATE TABLE invoice_line_item (
    id            UUID PRIMARY KEY,
    tenant_id     UUID          NOT NULL REFERENCES tenant (id),
    invoice_id    UUID          NOT NULL,
    position      INT           NOT NULL,
    description   VARCHAR(500)  NOT NULL,
    quantity      NUMERIC(19,4) NOT NULL CHECK (quantity > 0),
    unit_price    NUMERIC(19,4) NOT NULL CHECK (unit_price >= 0),
    tax_rate      NUMERIC(7,4)  NOT NULL DEFAULT 0 CHECK (tax_rate >= 0 AND tax_rate <= 100),
    line_subtotal NUMERIC(19,4) NOT NULL,
    line_tax      NUMERIC(19,4) NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    version       BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT fk_line_invoice FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoice (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_line_item_tenant_invoice ON invoice_line_item (tenant_id, invoice_id);

CREATE TABLE payment (
    id         UUID PRIMARY KEY,
    tenant_id  UUID          NOT NULL REFERENCES tenant (id),
    invoice_id UUID          NOT NULL,
    amount     NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    method     VARCHAR(20)   NOT NULL,
    paid_at    TIMESTAMPTZ   NOT NULL,
    reference  VARCHAR(100),
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by UUID,
    updated_by UUID,
    version    BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT fk_payment_invoice FOREIGN KEY (tenant_id, invoice_id) REFERENCES invoice (tenant_id, id)
);
CREATE INDEX idx_payment_tenant_invoice ON payment (tenant_id, invoice_id, paid_at);
