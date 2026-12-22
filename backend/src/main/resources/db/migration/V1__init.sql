-- V1 baseline. Flyway migrations are APPEND-ONLY: never edit this file once applied.
-- Domain tables (tenant, plan, app_user, ...) arrive in Phase 1+.

CREATE TABLE app_info (
    info_key   VARCHAR(100) PRIMARY KEY,
    info_value VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO app_info (info_key, info_value) VALUES ('schema_baseline', 'phase-0');
