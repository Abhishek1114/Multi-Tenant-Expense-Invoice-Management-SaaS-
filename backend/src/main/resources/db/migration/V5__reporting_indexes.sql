-- Phase 5: the other report queries are covered by the V3/V4 indexes.
CREATE INDEX idx_expense_tenant_decided ON expense (tenant_id, decided_at);
