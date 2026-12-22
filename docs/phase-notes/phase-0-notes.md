# Phase 0 Notes

## Status
Code complete. Not yet verified on the author's machine: run the acceptance checklist below, then tag `phase-0-complete`.

## What was built
- Maven project (Spring Boot 3.5.6, Java 21): Web, Security, Data JPA, Validation, Actuator, PostgreSQL, Flyway, Lombok, MapStruct, springdoc OpenAPI
- docker-compose with PostgreSQL 16
- Profiles dev / test / prod, externalised prod config
- Flyway baseline `V1__init.sql`
- `BaseEntity`, `TenantAwareEntity`
- Global exception handler (RFC 7807) + `ApiException` hierarchy
- Placeholder stateless SecurityConfig (health + Swagger public, rest 401)
- OpenAPI config with Bearer JWT scheme (ready for Phase 1)
- Testcontainers base test + smoke tests + exception handler tests
- Package skeleton from handoff section 4

## Key files / classes
- `com.yourapp.expenseinvoice.ExpenseInvoiceApplication`
- `...config.SecurityConfig`, `JpaAuditingConfig`, `OpenApiConfig`
- `...common.entity.BaseEntity`, `TenantAwareEntity`
- `...common.exception.GlobalExceptionHandler`, `ApiException`, `ResourceNotFoundException`, `ConflictException`, `BusinessRuleException`
- `...support.AbstractIntegrationTest` (test scope)

## Decisions made (and why)
See `docs/decisions-log.md` (#1-#8).

## Deviations from PROJECT_HANDOFF.md
- docker-compose lives in `docker/` (as in the suggested folder layout); run with `-f docker/docker-compose.yml`
- Added a temporary `SecurityConfig` (not listed in Phase 0) so Spring Security does not block health/Swagger
- `UserDetailsServiceAutoConfiguration` excluded in `application.yml` (remove in Phase 1)
- Maven wrapper not included (STS has embedded Maven)

## Database changes
- `V1__init.sql`: table `app_info` (info_key, info_value, created_at) with row `schema_baseline = phase-0`. No domain tables yet.

## API contracts added
- GET /actuator/health - public
- GET /actuator/info - public
- GET /swagger-ui.html, /v3/api-docs - public (disabled in prod)
- Everything else: 401 until Phase 1

## How to run & test
- `docker compose -f docker/docker-compose.yml up -d`
- `cd backend && mvn spring-boot:run`
- `cd backend && mvn verify` (Docker must be running)

## Known issues / tech debt
- `JpaAuditingConfig` returns empty auditor (created_by/updated_by null) until Phase 1
- No tenant resolver yet: do NOT create entities extending `TenantAwareEntity` before Phase 2 wires `CurrentTenantIdentifierResolver`, or Hibernate will fail at startup
- Swagger UI path covered by permitAll; revisit in Phase 8 security review

## Things the next phase must know
- IDs are UUID; `created_by`/`updated_by` are UUID (future AppUser id)
- Throw `ResourceNotFoundException` / `ConflictException` / `BusinessRuleException` from services; handler maps to 404/409/422
- Extend `AbstractIntegrationTest` for all integration tests (shared container)
- Replace `SecurityConfig` with JWT chain in Phase 1; wire `auditorProvider` to the current user
- Tenant-owned entities in Phase 1 (`AppUser`, `Plan`/`Tenant`): `Tenant` and `Plan` are global (extend `BaseEntity`); `AppUser` is tenant-owned. Registration happens before a tenant context exists, so Phase 2 must handle this explicitly
