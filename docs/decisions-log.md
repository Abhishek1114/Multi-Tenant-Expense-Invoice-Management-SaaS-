# Decisions Log

| # | Phase | Decision | Why |
|---|---|---|---|
| 1 | 0 | UUID primary keys (`GenerationType.UUID`) | No cross-tenant ID enumeration; matches handoff recommendation |
| 2 | 0 | Spring Boot 3.5.6, Java 21 | Latest 3.x line, satisfies "Spring Boot 3.x" |
| 3 | 0 | Base package `com.yourapp.expenseinvoice` (kept from handoff) | Rename later via STS Refactor > Rename if desired |
| 4 | 0 | `ddl-auto: validate`; Flyway owns schema | Reproducible schema |
| 5 | 0 | Singleton Testcontainers PostgreSQL shared per JVM | Fast, keeps Spring context cache valid |
| 6 | 0 | Errors via RFC 7807 `ProblemDetail` + `code` + `timestamp` | Uniform error JSON |
| 7 | 0 | `@TenantId` field lives on `TenantAwareEntity` (UUID); resolver comes in Phase 2 | Locked decision in handoff |
| 8 | 0 | Redis, MailHog, MinIO not in compose yet | Added in the phases that need them |
