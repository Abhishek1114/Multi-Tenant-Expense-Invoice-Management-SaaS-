# Expense & Invoice SaaS (multi-tenant)

Spring Boot 3.5 / Java 21 / PostgreSQL / Flyway. See `docs/PROJECT_HANDOFF.md` for the full plan.

## Prerequisites
- JDK 21
- Docker Desktop (running) - for the dev database AND for Testcontainers
- Spring Tool Suite 4 with Lombok installed (see below)

## Run (command line)
```bash
docker compose -f docker/docker-compose.yml up -d     # PostgreSQL on :5432
cd backend
mvn spring-boot:run                                   # profile "dev" by default
```
- Health:  http://localhost:8080/actuator/health
- Swagger: http://localhost:8080/swagger-ui.html

## Run (STS 4)
1. File > Import > Maven > Existing Maven Projects > select the `backend` folder.
2. Right-click project > Maven > Update Project (Alt+F5), tick "Force Update".
3. Run `ExpenseInvoiceApplication` via Boot Dashboard or Run As > Spring Boot App.

### One-time STS setup: Lombok
Download `lombok.jar` (https://projectlombok.org/download), run `java -jar lombok.jar`, point it to your STS
folder, install, then restart STS with "Clean". Without this, STS shows false errors on `@Getter`/`@Slf4j`
(Maven builds still work).

### One-time STS setup: Java 21
Window > Preferences > Java > Installed JREs: add a JDK 21 and make it the default.
Project > Properties > Java Compiler: compliance 21.

## Tests
```bash
cd backend
mvn verify      # needs Docker running (Testcontainers starts PostgreSQL)
```
In STS: right-click project > Run As > JUnit Test.

## Profiles
| Profile | Use | DB |
|---|---|---|
| dev (default) | local work | docker-compose Postgres, localhost:5432 |
| test | automated tests | Testcontainers (auto) |
| prod | deployment | env vars `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` |

Switch with `SPRING_PROFILES_ACTIVE=prod` or STS Run Configuration > Spring Boot > Profile.

## Conventions
IDs are UUID. Money is `BigDecimal` + currency. Errors are RFC 7807 ProblemDetail. Flyway migrations are append-only.
Never accept `tenantId` from a request. Full list: `docs/PROJECT_HANDOFF.md` section 8.
