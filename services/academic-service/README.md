# academic-service (ACA)

ACA is the source of truth for an institution's academic periods, education levels, grades/courses,
and groups/parallels with their capacity. The repository index (`services/README.md`) confirms
`academic-service` as the technical name; `academic-structure-service` is not created as a second
Gradle service.

## Scope and domain decisions

No ACA OpenAPI, gRPC, or domain contract is currently present in `libs/contracts`. This foundation
therefore implements only the concepts explicitly listed for MPC-498. The exact official labels,
state transitions, and future relationships must be confirmed in the ACA contract before exposing
business endpoints. Current state enums are provisional implementation states, not an assertion that
the missing contract has approved those exact values.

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
