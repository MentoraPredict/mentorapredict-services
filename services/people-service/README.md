# people-service (PEO)

Module B's REST facade and source of truth for people and their institutional profiles. This initial
foundation defines a person, student/teacher/guardian profiles, and student-to-guardian links. It
does not yet expose business REST endpoints or publish events.

## Architecture and data

Java 21 and Spring Boot versions come from the shared `mentora.servicio` convention plugin. The
domain keeps personal attributes as an opaque ciphertext value and does not duplicate them into the
student, teacher, or guardian profiles. The repository stores this value in `persona.datos_cifrados`
(`bytea`). This foundation has no encryption/decryption implementation and cannot verify that bytes
are ciphertext. The PEO contract and approved key-management integration must define the algorithm,
key format, and encryption boundary before any real personal data is accepted; plaintext must not be
passed to the repository.

Every table is tenant scoped, with composite tenant keys/foreign keys and forced row-level security.
The JDBC adapter requires `TenantContext` and sets `app.tenant_id` transaction-locally before each
query. The authenticated request boundary that populates `TenantContext` belongs to later work; a
client-provided tenant identifier is not accepted here. IDs are generated through the shared
`IdGenerator` (`UuidV7Generator`).

## Run locally

Start only the isolated PEO PostgreSQL instance and run the service:

```powershell
docker compose up -d people-postgres
./gradlew :services:people-service:bootRun --args="--spring.profiles.active=dev"
```

The local database is published on port 5434 by default. Set `PEO_DB_PORT`, `PEO_DB_NAME`,
`PEO_DB_USER`, `PEO_DB_PASSWORD`, `PEO_DB_MIGRATION_USER`, and `PEO_DB_MIGRATION_PASSWORD` to
override development defaults. QA and production require the database and migration variables
`DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`, and `DB_MIGRATION_PASSWORD` from their
deployment environment; no credentials are committed for those environments.

Health probes are available at `/actuator/health/liveness` and `/actuator/health/readiness`.

## Verification

```powershell
./gradlew :services:people-service:test
./gradlew :services:people-service:integrationTest
./gradlew :services:people-service:check
```

Integration tests start PostgreSQL 17 with separate migration and application roles using
Testcontainers. Docker must be running.
