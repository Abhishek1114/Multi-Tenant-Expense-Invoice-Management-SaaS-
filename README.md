# Multi-Tenant SaaS Expense & Invoice Management

Spring Boot 3.5 / Java 21 REST API. Many companies share one deployment; each one's data is isolated.

## Run with Docker (Command Prompt, repository root)

    copy .env.example .env
    notepad .env
    docker compose up -d --build

Set `JWT_SECRET` to 32 or more random characters. One way to get one:

    docker run --rm alpine sh -c "head -c 48 /dev/urandom | base64"

| What | Where |
|---|---|
| API | http://localhost:8080 |
| Swagger UI (`SWAGGER_ENABLED=true`) | http://localhost:8080/swagger-ui/index.html |
| Mail inbox | http://localhost:8025 |
| Health | http://localhost:8080/actuator/health |
| Metrics (header `Authorization: Bearer <METRICS_TOKEN>`) | http://localhost:8080/actuator/prometheus |

## Run from STS

Start the services with `docker compose up -d postgres redis mailhog`, then Run As > Run Configurations >
Spring Boot App > Profile: `dev`. There is no default profile. Tests use the `test` profile (Run As > JUnit Test).

## Configuration

| Variable | Purpose |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `DB_POOL_SIZE` | PostgreSQL |
| `JWT_SECRET` | Required, at least 32 bytes |
| `REDIS_URL` | Rate limiting |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS`, `MAIL_FROM` | SMTP |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins |
| `PLATFORM_API_KEY` | Tenant suspension endpoints |
| `METRICS_TOKEN` | Empty turns metrics off |
| `RECEIPTS_DIR` | Receipt folder |
| `SWAGGER_ENABLED`, `FORWARD_HEADERS`, `PORT`, `HTTP_MAX_THREADS` | Server |
| `SEED_ENABLED`, `SEED_PASSWORD` | Demo data |

## Architecture

```mermaid
flowchart LR
  C[Client] --> F[Correlation id, CORS, security headers]
  F --> J[JWT filter] --> T[Tenant context] --> G[Guard: tenant status, user, rate limit]
  G --> API[Controllers] --> S[Services] --> R[Repositories / Hibernate @TenantId]
  R --> DB[(PostgreSQL)]
  G --> RD[(Redis)]
  S --> ST[ReceiptStorage]
  S --> O[Email outbox] --> ES[EmailSender]
  JOB[Scheduled jobs, one tenant at a time] --> S
```

## Data model

```mermaid
erDiagram
  plan ||--o{ tenant : has
  tenant ||--o{ app_user : has
  tenant ||--o{ customer : has
  tenant ||--o{ expense_category : has
  tenant ||--o{ email_outbox : queues
  tenant ||--o{ tenant_sequence : numbers
  tenant ||--o| tenant_branding : has
  app_user ||--o{ refresh_token : holds
  app_user ||--o{ reporting_line : "employee or manager"
  app_user ||--o{ expense : submits
  customer ||--o{ invoice : billed
  customer ||--o{ recurring_invoice : billed
  invoice ||--|{ invoice_line_item : contains
  invoice ||--o{ payment : receives
  recurring_invoice ||--|{ recurring_invoice_line : contains
  expense_category ||--o{ expense : classifies
  expense ||--o{ approval_step : needs
  expense ||--o{ expense_status_history : logs
```

Every tenant-owned table carries `tenant_id`, and child rows use composite foreign keys that include it.

## Isolation

The tenant comes only from the signed token. Hibernate `@TenantId` filters entity queries; the hand-written
SQL (reports, quotas, user directory) filters by `tenant_id` itself. Another tenant's id answers 404.

See `docs/demo-script.md` for a walkthrough.
