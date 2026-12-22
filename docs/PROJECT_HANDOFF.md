# Multi-Tenant SaaS Expense & Invoice Management System — Handoff Document

> Purpose: single source of truth. Keep this file in the project folder root. Start every phase in a NEW chat, paste the phase's "Kickoff prompt", and attach this file plus the previous phase's handoff notes.

---

## 1. Project Summary

A multi-tenant SaaS backend where many companies (tenants) share one deployed application, but each company's data is fully isolated. Each tenant can:

- Manage **customers** and **invoices** (line items, partial payments, overdue tracking, PDF + email)
- Manage **expenses** with receipts and a multi-step **approval workflow**
- View **reports/dashboards** (spend by category, outstanding invoices, monthly summary)
- Use **role-based access** (ADMIN, FINANCE, MANAGER, EMPLOYEE)
- Operate under a **subscription plan** with usage limits (the SaaS layer itself)

**Stack:** Java 21, Spring Boot 3.x, Spring Security + JWT, Spring Data JPA/Hibernate 6, PostgreSQL, Flyway, MapStruct, Spring Validation, Redis (later), Testcontainers, Docker Compose, Maven.

**Scope:** backend REST API first. Frontend (React/Angular) is optional and out of scope until Phase 9.

---

## 2. Locked Architecture Decisions

| Decision | Choice | Reason |
|---|---|---|
| Tenancy model | Shared DB, shared schema, `tenant_id` column | Simplest, most common SaaS pattern |
| Tenant resolution | `tenantId` claim inside JWT | Clean for API-only backend; no spoofable header |
| Isolation mechanism | Hibernate 6 `@TenantId` + `CurrentTenantIdentifierResolver` (preferred) OR `@Filter`; optional PostgreSQL Row-Level Security as defense in depth | See pitfall below |
| Money | `BigDecimal`, `NUMERIC(19,4)`, plus ISO currency code per record | Never use double/float |
| IDs | UUID (or Long) primary keys; decide in Phase 0 and keep consistent | Avoid enumeration across tenants |
| Migrations | Flyway, versioned SQL | Reproducible schema |
| Workflow modelling | Explicit enum state machine with validated transitions | No loose status strings |
| Invoice numbering | Per-tenant sequence table with row lock (`INV-0001` per tenant) | Global DB sequence would leak/skip across tenants |

**Pitfall to remember:** Hibernate `@Filter` is NOT applied to `entityManager.find()` / `findById` by primary key. That is a cross-tenant leak risk. Prefer `@TenantId` (applies to find too), and always write a test that fetches another tenant's record by ID and expects "not found".

---

## 3. Domain Model (initial)

```
Tenant(id, name, subdomain, plan_id, status, created_at)
Plan(id, name, max_users, max_invoices_per_month, max_storage_mb, price)
AppUser(id, tenant_id, email, password_hash, role, enabled)
Customer(id, tenant_id, name, email, billing_address, tax_id)
Invoice(id, tenant_id, customer_id, number, status, issue_date, due_date, currency, subtotal, tax, total, amount_paid)
InvoiceLineItem(id, invoice_id, description, quantity, unit_price, tax_rate)
Payment(id, tenant_id, invoice_id, amount, method, paid_at, reference)
ExpenseCategory(id, tenant_id, name)
Expense(id, tenant_id, submitted_by, category_id, amount, currency, expense_date, description, receipt_url, status)
ApprovalStep(id, tenant_id, expense_id, approver_id, status, comment, decided_at)
TenantSequence(tenant_id, sequence_name, next_value)
AuditLog(id, tenant_id, actor_id, entity, entity_id, action, diff_json, created_at)
```

Common base fields for tenant-owned entities: `tenant_id`, `created_at`, `updated_at`, `created_by`, `updated_by`, `version` (optimistic locking).

**State machines**
- Invoice: `DRAFT → SENT → PARTIALLY_PAID → PAID`, plus `OVERDUE` (derived/scheduled) and `VOID`
- Expense: `DRAFT → SUBMITTED → APPROVED | REJECTED → REIMBURSED`

**Roles**
- ADMIN: everything in tenant, user management, settings
- FINANCE: invoices, payments, reimbursements, reports
- MANAGER: approve/reject expenses of their reports, view team reports
- EMPLOYEE: own expenses only

---

## 4. Target Package Structure

```
com.yourapp.expenseinvoice
 ├── config/        security, CORS, jackson, async, openapi
 ├── tenant/        Tenant entity, TenantContext, resolver, onboarding
 ├── auth/          login, JWT, refresh tokens, password handling
 ├── user/          user CRUD, roles
 ├── customer/
 ├── invoice/       entity, service, numbering, state machine, payments
 ├── expense/       entity, service, approval workflow
 ├── billing/       plans, usage tracking, quota enforcement
 ├── reporting/     aggregation queries, dashboard endpoints
 ├── notification/  email, templates
 ├── document/      PDF generation, receipt storage
 └── common/        base entities, exceptions, error handler, audit, utils
```

Suggested project folder layout (outside the code):

```
expense-saas/
 ├── docs/
 │   ├── PROJECT_HANDOFF.md        (this file)
 │   ├── phase-notes/
 │   │   ├── phase-0-notes.md
 │   │   ├── phase-1-notes.md
 │   │   └── ...                   (one per finished phase)
 │   ├── api-contracts.md
 │   └── decisions-log.md
 ├── backend/                      (Spring Boot project)
 └── docker/                       (compose files, init scripts)
```

---

## 5. How to Run Each Phase (workflow)

1. Open a **new chat**.
2. Attach/paste: this `PROJECT_HANDOFF.md` and the previous phase's `phase-N-notes.md` (and relevant source files if needed).
3. Paste that phase's **Kickoff prompt** (below).
4. Build and test in that chat.
5. At the end, ask: *"Write phase-N-notes.md using the template in section 7."* Save it in `docs/phase-notes/`.
6. Commit to git with tag `phase-N-complete`.

---

## 6. Phases

### Phase 0 — Foundation & Project Setup
**Goal:** a running, empty-but-well-structured Spring Boot app with database, migrations, and conventions in place.

**What happens**
- Generate Spring Boot 3.x project (Web, Security, Data JPA, Validation, PostgreSQL, Flyway, Lombok, Actuator)
- `docker-compose.yml` with PostgreSQL (and later Redis)
- Flyway baseline migration `V1__init.sql`
- `BaseEntity` and `TenantAwareEntity` abstract classes (audit fields, version)
- Global exception handler with a consistent error JSON (`ProblemDetail` / RFC 7807)
- Profiles: `dev`, `test`, `prod`; externalized config
- Testcontainers base test class
- OpenAPI/Swagger setup
- Decide: UUID vs Long IDs; package naming; code style

**Deliverables:** app boots, `/actuator/health` is UP, one passing Testcontainers test, README with run instructions.

**Acceptance:** `docker compose up` + `mvn spring-boot:run` works from a clean clone.

**Kickoff prompt**
```
I'm building the Multi-Tenant SaaS Expense/Invoice system described in the attached PROJECT_HANDOFF.md.
We are starting PHASE 0 (Foundation & Project Setup). Follow the Locked Architecture Decisions.
Generate the Maven project structure, pom.xml, docker-compose, application profiles, Flyway V1 baseline,
BaseEntity/TenantAwareEntity, global exception handler, and a Testcontainers base test.
Explain each file briefly. At the end, produce phase-0-notes.md using the template in section 7.
```

---

### Phase 1 — Tenant Onboarding, Users & Authentication
**Goal:** tenants can sign up, users can log in, and every JWT carries `tenantId` and `role`.

**What happens**
- `Tenant`, `Plan`, `AppUser` entities + migrations
- Tenant registration endpoint (creates tenant + first ADMIN user in one transaction)
- Password hashing (BCrypt/Argon2), login endpoint, JWT access token + refresh token
- Spring Security config: stateless, JWT filter, method security (`@PreAuthorize`)
- Role model (ADMIN, FINANCE, MANAGER, EMPLOYEE)
- User management endpoints (ADMIN invites/creates/disables users)
- Email uniqueness scoped per tenant (decide: global vs per-tenant, document it)

**Deliverables:** `POST /auth/register-tenant`, `POST /auth/login`, `POST /auth/refresh`, `/users` CRUD, secured by role.

**Acceptance:** token contains `tenantId`, `userId`, `role`; role-restricted endpoints return 403 correctly; passwords never logged or returned.

**Kickoff prompt**
```
Continuing the project in PROJECT_HANDOFF.md. Attached: phase-0-notes.md.
We are on PHASE 1 (Tenant Onboarding, Users & Auth). Implement Tenant/Plan/AppUser, tenant registration,
login/refresh with JWT carrying tenantId+role, Spring Security config, and user management with RBAC.
Include tests for auth and role enforcement. End with phase-1-notes.md.
```

---

### Phase 2 — Tenant Context & Data Isolation (the core)
**Goal:** it must be impossible for one tenant to read or write another tenant's data.

**What happens**
- `TenantContext` (ThreadLocal or Spring-scoped), populated by a security filter from the JWT and always cleared in `finally`
- Hibernate 6 `@TenantId` + `CurrentTenantIdentifierResolver` (or `@Filter` approach, with the findById caveat handled)
- Auto-set `tenant_id` on insert; reject mismatched tenant on update
- Handle background threads/async: propagate or explicitly set tenant
- Optional: PostgreSQL Row-Level Security policies as second layer
- **Isolation test suite** using Testcontainers: two tenants, cross-access attempts on list, get-by-id, update, delete, native queries, and JPQL

**Deliverables:** isolation proven by automated tests; documented list of things that bypass isolation (native queries, async jobs, admin/system ops) and how each is handled.

**Acceptance:** Tenant A requesting Tenant B's record by valid ID gets 404; test suite fails if isolation is removed.

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-1-notes.md.
PHASE 2: implement TenantContext, JWT-to-context filter, Hibernate tenant isolation (prefer @TenantId),
automatic tenant_id assignment, and a thorough cross-tenant isolation test suite with Testcontainers.
Cover findById, lists, updates, deletes, native queries and async threads. End with phase-2-notes.md.
```

---

### Phase 3 — Customers & Invoices
**Goal:** full invoice lifecycle with correct money handling.

**What happens**
- `Customer` CRUD with search/pagination
- `Invoice` + `InvoiceLineItem`, totals computed server-side (never trust client totals)
- Per-tenant invoice numbering via `TenantSequence` with pessimistic lock; test concurrency
- Invoice state machine with validated transitions
- `Payment` recording: partial payments, overpayment rejection, status auto-update
- Multi-currency field per invoice (no FX conversion yet, just store currency)
- Overdue detection logic (computed in query; scheduling comes in Phase 6)
- DTOs + MapStruct, validation, optimistic locking on invoice updates

**Deliverables:** `/customers`, `/invoices`, `/invoices/{id}/send`, `/invoices/{id}/payments`, `/invoices/{id}/void`.

**Acceptance:** 50 concurrent invoice creations for one tenant produce unique, gapless numbers; illegal transitions return 409/422; rounding is consistent (define scale and `RoundingMode`).

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-2-notes.md.
PHASE 3: build Customer and Invoice modules: line items, server-side totals with BigDecimal,
per-tenant invoice numbering using a locked sequence table, invoice state machine, partial payments.
Include a concurrency test for numbering. End with phase-3-notes.md.
```

---

### Phase 4 — Expenses & Approval Workflow
**Goal:** employees submit expenses; managers approve; finance reimburses.

**What happens**
- `ExpenseCategory`, `Expense`, `ApprovalStep` entities
- Receipt upload (start with local/S3-compatible storage like MinIO; store URL/key only), file type and size validation
- Expense state machine: Draft → Submitted → Approved/Rejected → Reimbursed
- Approval rules: manager of submitter approves; optional threshold rule (e.g. > X needs finance approval too)
- Self-approval prevention; comment required on rejection
- Role-aware listing: employee sees own, manager sees team, finance sees all
- Audit trail of status changes

**Deliverables:** `/expenses`, `/expenses/{id}/submit|approve|reject|reimburse`, `/expense-categories`, receipt endpoints.

**Acceptance:** employee cannot approve own expense; invalid transitions rejected; every transition logged.

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-3-notes.md.
PHASE 4: implement the Expense module with categories, receipt upload (MinIO or local abstraction),
approval workflow state machine, threshold-based approval rule, self-approval prevention, and role-aware listing.
Include tests. End with phase-4-notes.md.
```

---

### Phase 5 — Reporting & Dashboards
**Goal:** useful aggregated data per tenant, fast.

**What happens**
- Endpoints: spend by category/month, outstanding & overdue invoices, receivables aging buckets (0-30, 31-60, 61-90, 90+), top customers, expense approval turnaround, simple monthly P&L snapshot
- Efficient queries: JPQL/native aggregates, projections/DTO queries, proper indexes (`tenant_id` composite indexes)
- Date-range filters, currency handling (group by currency, no conversion)
- Optional caching with Redis (tenant-scoped keys!)
- CSV export of reports

**Deliverables:** `/reports/*` endpoints with documented query params.

**Acceptance:** reports only include the caller's tenant (verified by isolation tests extended to reports); queries use indexes (check with `EXPLAIN`).

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-4-notes.md.
PHASE 5: build reporting endpoints (spend by category/month, receivables aging, overdue invoices, top customers,
approval turnaround, monthly P&L) with efficient aggregate queries, composite indexes, CSV export,
and tenant-scoped caching. Extend isolation tests to reports. End with phase-5-notes.md.
```

---

### Phase 6 — Documents, Email & Background Jobs
**Goal:** invoices leave the system as PDFs and emails; recurring work runs automatically.

**What happens**
- Invoice PDF generation (Thymeleaf template → PDF via OpenPDF/Flying Saucer or similar), tenant branding fields (name, address, logo)
- Email sending (Spring Mail; MailHog in dev) with HTML templates: invoice sent, payment received, reminder, expense approved/rejected
- `@Async` executor with tenant context propagation (task decorator)
- Scheduled jobs: mark overdue invoices, send reminders, generate recurring invoices
- Retry and failure handling; outbox table or simple retry for emails (decide and document)
- Scheduler must iterate tenants safely and set tenant context per run (ShedLock if multi-instance)

**Deliverables:** `GET /invoices/{id}/pdf`, send-by-email flow, scheduled jobs.

**Acceptance:** async/scheduled code never runs without a tenant context; failed email does not break invoice send; PDF totals match DB totals.

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-5-notes.md.
PHASE 6: implement invoice PDF generation, email notifications with templates (MailHog for dev),
async execution with tenant context propagation, and scheduled jobs for overdue marking, reminders and
recurring invoices (tenant-safe, ShedLock-ready). End with phase-6-notes.md.
```

---

### Phase 7 — SaaS Billing, Plans & Quotas
**Goal:** the "SaaS" part: plans, limits, and enforcement.

**What happens**
- `Plan` tiers (e.g. FREE, PRO, ENTERPRISE) with limits: users, invoices/month, storage
- Usage tracking per tenant (counters per period)
- Quota enforcement via service-layer check or annotation/AOP; clear `402/403/429` responses
- Per-tenant API rate limiting (Bucket4j + Redis)
- Plan upgrade/downgrade endpoints; tenant suspension (blocked login/API for suspended tenants)
- Optional: mock payment provider / Stripe test-mode webhook for subscription status

**Deliverables:** `/billing/plan`, `/billing/usage`, enforced limits, rate limiter.

**Acceptance:** FREE tenant hitting invoice limit is blocked while PRO tenant is not; suspended tenant cannot call APIs; rate limits are per-tenant not global.

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-6-notes.md.
PHASE 7: implement plans, usage counters, quota enforcement (AOP or service checks), per-tenant rate limiting
with Bucket4j + Redis, tenant suspension, and plan change endpoints. Add tests for limits.
End with phase-7-notes.md.
```

---

### Phase 8 — Hardening, Observability & Delivery
**Goal:** production-grade quality and a polished demo.

**What happens**
- Audit log completeness review; soft delete where appropriate
- Security review: OWASP checklist, input validation, CORS, security headers, secrets management, refresh token rotation/revocation
- Observability: Actuator, Micrometer metrics tagged by tenant (mind cardinality), structured JSON logs with `tenantId` in MDC, correlation IDs
- Performance: indexes review, N+1 detection, pagination everywhere
- Test coverage: unit + integration + isolation suite; coverage report (JaCoCo)
- Dockerfile (multi-stage), full docker-compose (app, Postgres, Redis, MailHog, MinIO)
- CI pipeline (GitHub Actions: build, test, Testcontainers)
- Final docs: README, architecture diagram, API docs, ER diagram, demo script with seed data for 2 tenants

**Acceptance:** one-command startup; CI green; demo script shows isolation, approval flow, invoice PDF, quota block.

**Kickoff prompt**
```
Continuing PROJECT_HANDOFF.md. Attached: phase-7-notes.md.
PHASE 8: harden and ship. Do a security and performance review, add MDC logging with tenantId, tenant-tagged
metrics, multi-stage Dockerfile, full docker-compose, GitHub Actions CI, JaCoCo, seed data for two demo tenants,
and final README/architecture docs. End with phase-8-notes.md and a demo walkthrough script.
```

---

### Phase 9 (Optional) — Frontend or Tenancy v2
Pick one:
- **9A Frontend:** React or Angular SPA (login, dashboard, invoices, expenses, approvals) consuming the API
- **9B Schema-per-tenant:** implement `MultiTenantConnectionProvider` + schema provisioning on signup, compare with the shared-schema approach, document trade-offs
- **9C Extras:** FX conversion, OCR on receipts, webhooks, SSO/OAuth2, audit export

---

## 7. Phase Handoff Notes Template (`phase-N-notes.md`)

At the end of every phase, ask the AI to fill this out and save it:

```
# Phase N Notes

## Status
Complete / partial (list what is missing)

## What was built
- bullet list of features and endpoints

## Key files / classes (with package paths)
- ...

## Decisions made (and why)
- ...

## Deviations from PROJECT_HANDOFF.md
- ...

## Database changes
- migration files added (V#__name.sql) and summary

## API contracts added
- METHOD /path — purpose, roles allowed

## How to run & test
- commands

## Known issues / tech debt
- ...

## Things the next phase must know
- gotchas, conventions, utilities to reuse
```

---

## 8. Conventions (apply in every phase)

- All tenant-owned tables have `tenant_id NOT NULL` and an index starting with `tenant_id`
- Controllers return DTOs, never entities; mapping via MapStruct
- Money = `BigDecimal` + currency code; scale 4 in DB, 2 on display
- All writes go through services with `@Transactional`; controllers stay thin
- Never accept `tenantId` from request bodies/params; always from `TenantContext`
- Every new feature ships with: unit tests, integration test, and a cross-tenant access test
- Errors use a uniform problem-detail JSON format
- Flyway migrations are append-only; never edit an applied migration
- Log `tenantId` and `userId` in MDC; never log passwords, tokens, or full PII

---

## 9. Progress Tracker

| Phase | Name | Status | Chat link / date | Notes file |
|---|---|---|---|---|
| 0 | Foundation & Setup | ☐ | | |
| 1 | Tenants, Users & Auth | ☐ | | |
| 2 | Tenant Context & Isolation | ☐ | | |
| 3 | Customers & Invoices | ☐ | | |
| 4 | Expenses & Approvals | ☐ | | |
| 5 | Reporting & Dashboards | ☐ | | |
| 6 | PDF, Email & Jobs | ☐ | | |
| 7 | Billing, Plans & Quotas | ☐ | | |
| 8 | Hardening & Delivery | ☐ | | |
| 9 | Optional extension | ☐ | | |

---

## 10. Interview / Portfolio Talking Points

- Why shared-schema `tenant_id` and what the trade-offs vs schema-per-tenant/db-per-tenant are
- The `@Filter` vs `@TenantId` findById pitfall and how isolation is proven by tests
- Per-tenant gapless invoice numbering under concurrency
- State machines for invoice and expense workflows
- Tenant context propagation into async and scheduled jobs
- Quota enforcement and per-tenant rate limiting
