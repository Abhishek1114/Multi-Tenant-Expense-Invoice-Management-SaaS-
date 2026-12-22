-- Phase 4: expense categories, expenses (+receipt metadata), approval steps, status history, reporting lines.
-- Renumber the version prefix if V4 is taken. app_user needs UNIQUE (tenant_id, id) so child tables can use
-- composite (tenant_id, user_id) foreign keys: the database then refuses cross-tenant references.

ALTER TABLE app_user ADD CONSTRAINT uq_app_user_tenant_id UNIQUE (tenant_id, id);

CREATE TABLE reporting_line (
    id          UUID PRIMARY KEY,
    tenant_id   UUID        NOT NULL REFERENCES tenant (id),
    employee_id UUID        NOT NULL,
    manager_id  UUID        NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    version     BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_reporting_line_employee UNIQUE (tenant_id, employee_id),
    CONSTRAINT ck_reporting_line_not_self CHECK (employee_id <> manager_id),
    CONSTRAINT fk_reporting_employee FOREIGN KEY (tenant_id, employee_id) REFERENCES app_user (tenant_id, id),
    CONSTRAINT fk_reporting_manager  FOREIGN KEY (tenant_id, manager_id)  REFERENCES app_user (tenant_id, id)
);
CREATE INDEX idx_reporting_line_manager ON reporting_line (tenant_id, manager_id);

CREATE TABLE expense_category (
    id         UUID PRIMARY KEY,
    tenant_id  UUID         NOT NULL REFERENCES tenant (id),
    name       VARCHAR(100) NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by UUID,
    updated_by UUID,
    version    BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_expense_category_tenant_id UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX uq_expense_category_name ON expense_category (tenant_id, lower(name));

CREATE TABLE expense (
    id                      UUID PRIMARY KEY,
    tenant_id               UUID          NOT NULL REFERENCES tenant (id),
    submitted_by            UUID          NOT NULL,
    category_id             UUID          NOT NULL,
    amount                  NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency                VARCHAR(3)    NOT NULL,
    expense_date            DATE          NOT NULL,
    description             VARCHAR(1000),
    status                  VARCHAR(20)   NOT NULL,
    manager_id              UUID,            -- snapshot of the submitter's manager at submission time
    current_stage           VARCHAR(20),
    submitted_at            TIMESTAMPTZ,
    decided_at              TIMESTAMPTZ,
    reimbursed_at           TIMESTAMPTZ,
    reimbursement_reference VARCHAR(100),
    receipt_key             VARCHAR(300),
    receipt_filename        VARCHAR(200),
    receipt_content_type    VARCHAR(100),
    receipt_size            BIGINT,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by              UUID,
    updated_by              UUID,
    version                 BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_expense_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_expense_submitter FOREIGN KEY (tenant_id, submitted_by) REFERENCES app_user (tenant_id, id),
    CONSTRAINT fk_expense_manager   FOREIGN KEY (tenant_id, manager_id)   REFERENCES app_user (tenant_id, id),
    CONSTRAINT fk_expense_category  FOREIGN KEY (tenant_id, category_id)  REFERENCES expense_category (tenant_id, id),
    CONSTRAINT ck_expense_status CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED','REIMBURSED')),
    CONSTRAINT ck_expense_stage  CHECK (current_stage IS NULL OR current_stage IN ('MANAGER','FINANCE'))
);
CREATE INDEX idx_expense_tenant_submitter ON expense (tenant_id, submitted_by, status);
CREATE INDEX idx_expense_tenant_manager   ON expense (tenant_id, manager_id, status);
CREATE INDEX idx_expense_tenant_stage     ON expense (tenant_id, status, current_stage);
CREATE INDEX idx_expense_tenant_date      ON expense (tenant_id, expense_date);
CREATE INDEX idx_expense_tenant_category  ON expense (tenant_id, category_id);

CREATE TABLE approval_step (
    id          UUID PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant (id),
    expense_id  UUID         NOT NULL,
    sequence    INT          NOT NULL,
    stage       VARCHAR(20)  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    approver_id UUID,
    comment     VARCHAR(1000),
    decided_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    version     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_approval_step_seq UNIQUE (tenant_id, expense_id, sequence),
    CONSTRAINT fk_step_expense  FOREIGN KEY (tenant_id, expense_id)  REFERENCES expense (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_step_approver FOREIGN KEY (tenant_id, approver_id) REFERENCES app_user (tenant_id, id),
    CONSTRAINT ck_step_stage  CHECK (stage IN ('MANAGER','FINANCE')),
    CONSTRAINT ck_step_status CHECK (status IN ('PENDING','APPROVED','REJECTED'))
);
CREATE INDEX idx_approval_step_expense ON approval_step (tenant_id, expense_id);

CREATE TABLE expense_status_history (
    id          UUID PRIMARY KEY,
    tenant_id   UUID         NOT NULL REFERENCES tenant (id),
    expense_id  UUID         NOT NULL,
    action      VARCHAR(30)  NOT NULL,
    from_status VARCHAR(20),
    to_status   VARCHAR(20)  NOT NULL,
    actor_id    UUID         NOT NULL,
    comment     VARCHAR(1000),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    version     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT fk_history_expense FOREIGN KEY (tenant_id, expense_id) REFERENCES expense (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_history_actor   FOREIGN KEY (tenant_id, actor_id)   REFERENCES app_user (tenant_id, id)
);
CREATE INDEX idx_history_expense ON expense_status_history (tenant_id, expense_id, created_at);
