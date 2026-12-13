# academic-service (ACA)

ACA is the source of truth for an institution's academic periods, education levels, grades/courses,
and groups/parallels with their capacity. The repository index (`services/README.md`) confirms
`academic-service` as the technical name; `academic-structure-service` is not created as a second
Gradle service.

## Scope and domain decisions

A gRPC contract candidate exists in `libs/contracts/proto/academic-service/v1`; it is not an
approved or implemented business API. This foundation does not expose a REST or gRPC business API. The application layer provides input ports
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
uniqueness, indexes, forced RLS, and grants to the legacy `svc_app` role. The JDBC adapter requires the
shared `TenantContext` and sets `app.tenant_id` transaction-locally before each operation. Each
service uses its own database named `academic`, with institution data isolated by `tenant_id`.

Multi-step operations such as group creation and period activation run in a transaction. Capacity
changes use an optimistic version check; the database also enforces a single active period per
tenant. Every use case requires a `TenantContext` established by a future authenticated internal
adapter. No role/identity contract for ACA is present in `libs/contracts`, so no roles or trust
claims are invented here.

Course creation and update, and group creation, retain shared row locks through their transaction
while validating related states. When multiple rows are needed the order is period, education
level, then course. Group validation reads the course once to identify its level, locks that level
and then locks and rereads the course; a changed level reference causes a conflict. Period activation
updates only its state and relies on the tenant-scoped unique index for concurrent activations.
A level cannot be deactivated while it has active courses; deactivation exclusively locks it before
checking its courses. A course cannot be deactivated while it has planned or open groups in planned
or active periods; deactivation locks the level and then exclusively locks the course before
checking groups. Creation and activation paths share these locks. Historical records are retained.
The group check does not lock periods in reverse order; the only current period state change is
planned to active, and both are considered current. Any future close, reopen or group-state
operation must define a compatible locking protocol. Do not make remote calls in these transactions.
Period edits use expected versions to reject concurrent stale updates.

## Local development

### Flyway locations and independent roles

V1 and V2 are immutable historical migrations. The V1 files in `db/migration` and
`db/aca-fresh` have different checksums. Choose exactly one root and add the common location:

| Database history | `SPRING_FLYWAY_LOCATIONS` |
| --- | --- |
| New, empty database with independent ACA roles | `classpath:db/aca-fresh,classpath:db/aca-common` |
| Existing compatible historical V1/V2 | `classpath:db/migration,classpath:db/aca-common` |
| Existing compatible `aca-fresh` V1/V2 | `classpath:db/aca-fresh,classpath:db/aca-common` |

Never select both roots together, switch a database to the other V1, or use repair, clean or
baseline to bypass a mismatch. If the history, checksum, schema, owner or effective configuration is
unknown, stop and consult the database owner before deployment. Inspect `flyway_schema_history`
versions, checksums and success flags against the exact application artifact and inspect object
ownership and existing effective privileges. Keep a verified recovery plan under the platform's
normal procedures. The default Spring location and the Module B Compose default remain historical;
select both locations explicitly for every installation, including Compose via
`ACA_FLYWAY_LOCATIONS`. Do not point a new database with only ACA roles at historical V1: it requires
`svc_app` before V3 can execute.

Common V4 adds a nonnegative `bigint` period version with default zero, including existing rows.
Period edits and activation require an expected `long` version in the internal application ports;
successful changes increment it, and stale versions are rejected. Activation changes only state and
version. MPC-499 must agree and update the candidate gRPC contract to return and accept expected
period versions, distinguish stale versions, incompatible state and absence, and reconcile client
compatibility before exposing these operations. The shared candidate has not been changed here.
Group capacity versions also use `long` throughout the internal port and JDBC adapter.

Names and codes are limited to the PostgreSQL varchar lengths using Unicode code points after Java
normalization. Java `strip` and `Locale.ROOT` uppercasing may differ from PostgreSQL `btrim` and
database-collation `upper`, particularly for Unicode; PostgreSQL also cannot store NUL. Agree a
common normalization and character policy before claiming identical acceptance for every input.

For example, for a **new and empty** database after independent roles have been provisioned:

```powershell
$env:SPRING_FLYWAY_LOCATIONS = 'classpath:db/aca-fresh,classpath:db/aca-common'
```

Provisioning is external to Flyway. The restricted `aca_app` requires database CONNECT, schema
USAGE and SELECT, INSERT and UPDATE on the four ACA tables. V3 grants those three permissions only;
it neither grants nor revokes DELETE and does not change `svc_app` grants. The unchanged fresh V1
already grants DELETE, while historical databases can have different effective privileges through
other grants or memberships. Inspect effective privileges and coordinate any DELETE or legacy
`svc_app` revocation separately; V3 does not guarantee their absence. Do not create or change the
shared `svc_app` role as a workaround. `aca_app` must not own the tables, have DDL access,
SUPERUSER or BYPASSRLS, or access Flyway history. RLS remains enabled and forced.

`aca_migrator` needs database CONNECT and the schema and object ownership or authority required to
run Flyway, modify ACA objects and manage its history. On a historical database whose objects or
history belong to `svc_migrator`, schema CREATE alone is insufficient. Platform/DBA must inspect
ownership and agree a narrowly scoped transfer or equivalent approved procedure before migration.
The test simulates a transfer of the four tables and Flyway history only; it is not a production
runbook or authorization to change shared roles. Provision credentials privately and confirm
privileges before startup.

Dev defaults still reference `svc_app` and `svc_migrator`; override `DB_URL`, `DB_USER`,
`DB_PASSWORD`, `DB_MIGRATION_USER` and `DB_MIGRATION_PASSWORD` to use independent roles. QA and
production receive those values externally. The V3 strategy and integration tests require execution
and platform review before any deployment.

Health probes are `/actuator/health/liveness` and `/actuator/health/readiness`; readiness includes
PostgreSQL. Only `health` and `info` actuator endpoints are exposed.

In PowerShell, verify the probes after startup:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health/liveness
Invoke-RestMethod http://localhost:8080/actuator/health/readiness
```

## Verification

```powershell
.\gradlew.bat :services:academic-service:test
.\gradlew.bat :services:academic-service:integrationTest
.\gradlew.bat :services:academic-service:build
.\gradlew.bat :services:academic-service:jacocoTestReport
```

Unit tests exercise domain values and invariants. Integration tests use Testcontainers PostgreSQL
17 with separate migration and application roles to verify migration safety, persistence, RLS,
tenant isolation, and composite relationship constraints. Docker must be running for
`integrationTest`.

## Acceptance status reviewed for MPC-501

| Criterion | Status | Evidence or pending dependency |
| --- | --- | --- |
| Period date invariants, activation state, and group capacity invariants | Implemented; unit checked | Domain tests, `:services:academic-service:test` |
| Optimistic group capacity version | Implemented; unit checked | `ParaleloGrupo.actualizarCupo` and its version/invariant tests; database race check remains in integration tests |
| Tenant-scoped persistence and cross-tenant relationship constraints | Integration tests passed with legacy roles | `AislamientoRlsIT` and `RelacionesTenantIT`; independent ACA-role setup remains blocked |
| Flyway schema, composite keys, forced RLS, app-role restrictions | Pending verification | V3 and both migration paths require execution of the updated integration tests; historical ownership requires DBA coordination. |
| ArchUnit H1–H10, Checkstyle, SpotBugs, compilation, unit tests | Passed | `:services:academic-service:build` |
| Health probes and actuator exposure | Test present; passed as part of `build` | `SaludApiTest` |
| ACA REST/gRPC contract and endpoint authorization | Pending | A gRPC candidate exists, but no business adapter is implemented. |
| ACA event contracts, Kafka publication, and transactional Outbox | Pending | No approved ACA Avro schema, topic/consumer matrix, or common event envelope exists. The current shared `OutboxStore` implementation opens its own JDBC connections and cannot join the business transaction. |
| Application startup against PostgreSQL with independent ACA roles | Pending verification | Select `aca-fresh` and `aca-common` for a new database; historical upgrades depend on ownership and history. |

The contract and Outbox gaps are recorded rather than filled with guessed topic names, payloads,
authorization rules, or transaction behavior. The requested event and security contract tests cannot
be considered complete until those shared contracts and mechanisms are available.
