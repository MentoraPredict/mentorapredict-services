# academic-service (ACA)

ACA is the source of truth for an institution's academic periods, education levels, grades/courses,
and groups/parallels with their capacity. The repository index (`services/README.md`) confirms
`academic-service` as the technical name; `academic-structure-service` is not created as a second
Gradle service.

## Scope and domain decisions

No ACA OpenAPI, gRPC, or domain contract is currently present in `libs/contracts`. This foundation
therefore does not expose a REST or gRPC business API. The application layer provides input ports
for creating, reading, updating, and activating periods; managing levels, courses, groups, and
capacities; and reading the tenant's complete structure. These ports are ready to be bound to the
official internal contract when it is supplied. No second public REST facade is created in ACA.
Current state enums remain implementation states pending confirmation by the official contract.

`PeriodoAcademico` owns the institution's calendar dates. `NivelEducativo` orders the levels in its
catalog; `GradoCurso` belongs to one level; `ParaleloGrupo` belongs to one period and one
grade/course. `CupoAcademico` protects positive capacity and occupancy bounds. Personal and
enrollment data are outside ACA's scope. The application and domain packages do not depend on
Spring or persistence. IDs enter the model from the application boundary; domain code does not
generate random identifiers or read clocks.

PostgreSQL stores all four aggregates with tenant-scoped primary/foreign keys, institutional
uniqueness, indexes, forced RLS, and `svc_app` least-privilege grants. The JDBC adapter requires the
shared `TenantContext` and sets `app.tenant_id` transaction-locally before each operation. Each
institution uses a dedicated database named `academic`; the local cluster can be the shared
`mentora-postgres` from the root Compose file.

Multi-step operations such as group creation and period activation run in a transaction. Capacity
changes use an optimistic version check; the database also enforces a single active period per
tenant. Every use case requires a `TenantContext` established by a future authenticated internal
adapter. No role/identity contract for ACA is present in `libs/contracts`, so no roles or trust
claims are invented here.

## Local development

Start the shared PostgreSQL container and create ACA's independent database. Do this once; the
`svc_app` and `svc_migrator` roles are initialized by the shared local PostgreSQL configuration:

```powershell
docker compose up -d postgres
docker exec mentora-postgres psql -U mentora -d postgres -c "CREATE DATABASE academic"
docker exec mentora-postgres psql -U mentora -d academic -c "GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator" -c "GRANT USAGE ON SCHEMA public TO svc_app"
./gradlew :services:academic-service:bootRun --args="--spring.profiles.active=dev"
```

Dev defaults use `localhost:${POSTGRES_PORT:-5432}/academic` and local role passwords from the
shared Compose role setup. Override `ACA_DB_NAME`, `POSTGRES_PORT`, `DB_URL`, `DB_USER`,
`DB_PASSWORD`, `DB_MIGRATION_USER`, and `DB_MIGRATION_PASSWORD` as needed. QA and production require
the five `DB_*` variables from their environment and have no credentials in the repository.

Health probes are `/actuator/health/liveness` and `/actuator/health/readiness`; readiness includes
PostgreSQL. Only `health` and `info` actuator endpoints are exposed.

## Verification

```powershell
./gradlew :services:academic-service:test
./gradlew :services:academic-service:integrationTest
./gradlew :services:academic-service:build
```

Unit tests exercise domain values and invariants. Integration tests use Testcontainers PostgreSQL
17 with separate migration and application roles to verify migration safety, persistence, RLS,
tenant isolation, and composite relationship constraints. Docker must be running for
`integrationTest`.
