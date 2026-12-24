-- Phase 7: plan currency and an index for the monthly invoice count.
ALTER TABLE plan ADD COLUMN currency VARCHAR(3) NOT NULL DEFAULT 'USD';

CREATE INDEX idx_invoice_tenant_created ON invoice (tenant_id, created_at);
