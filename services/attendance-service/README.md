# attendance-service (ATT)

## Responsibility

Attendance sessions and explicit attendance records. A missing record means **no attendance decision has been recorded**; it is never interpreted as an absence. Justification workflows are owned by MPC-424. Thresholds, alerts and reports are outside this service.

## Module C position

- Code: ATT
- Database: `asistencia_db` (`db-att`)
- Classroom ownership: the `aulaId` is an external identifier owned by AUL; this service does not create a cross-service database foreign key.

## HTTP API

The OpenAPI 3.1 contract is `libs/contracts/openapi/attendance-service.yaml`.

| Method | Route | Purpose |
| --- | --- | --- |
| POST | `/v1/sesiones` | Open a session for an aula and date |
| GET | `/v1/sesiones/{sesionId}` | Read a session |
| POST | `/v1/sesiones/{sesionId}/cierre` | Close a session idempotently |
| POST | `/v1/asistencias` | Record one student's attendance |
| GET | `/v1/sesiones/{sesionId}/asistencias` | List only explicitly recorded students |

Business routes require `X-Tenant-Id`. In deployed environments this value must be injected or overwritten by the authenticated platform gateway from the verified institution claim; clients must not be trusted to choose another tenant. The service applies PostgreSQL row-level security in every transaction using transaction-local `app.tenant_id`.

Attendance states: `PRESENTE`, `ATRASO`, `FALTA_JUSTIFICADA`, `FALTA_INJUSTIFICADA` and `PERMISO`. The request cannot supply timestamps: all business timestamps come from the injected server clock.

## Persistence and events

Flyway creates `sesion_asistencia`, `registro_asistencia`, `outbox` and `inbox`. Unique constraints prevent duplicate sessions for the same aula/date and duplicate student records in one session. A row update locks the session while a record is inserted, serializing attendance writes against session closure.

The payload schemas are defined in `libs/contracts/avro/mp.att.asistencia.v1.avdl`. The following events are stored in the same database transaction as their business change:

- `SesionAbierta`
- `AsistenciaRegistrada`
- `SesionCerrada`

The service writes to the transactional outbox; it does not publish directly to Kafka from the request thread. A shared outbox dispatcher is an infrastructure dependency and must be enabled in the deployment to deliver these rows to the topic `mp.att.asistencia.v1`. Closing an already closed session does not add another `SesionCerrada` row.

The inbox table is provisioned for idempotent consumption; consumer wiring is outside MPC-423.

## Run locally

Create the service database and grant the shared local roles:

```bash
docker compose up -d
docker exec mentora-postgres psql -U mentora -d mentora -c "CREATE DATABASE asistencia_db"
docker exec mentora-postgres psql -U mentora -d asistencia_db \\
  -c "GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator" \\
  -c "GRANT USAGE ON SCHEMA public TO svc_app"
```

If your local PostgreSQL container uses a different administrator, replace `mentora` with that local role.

```bash
docker compose up -d
./gradlew :services:attendance-service:spotlessApply :services:attendance-service:build
./gradlew :services:attendance-service:bootRun --args="--spring.profiles.active=dev"
```

The local profile uses development-only credentials matching the repository's local PostgreSQL roles. Never reuse them in QA or production.

## Tests

```bash
./gradlew :services:attendance-service:test
./gradlew :services:attendance-service:integrationTest

# Optional load check: 40 simultaneous students; requires k6 and a fresh AULA_ID UUID
BASE_URL=http://localhost:8080 TENANT_ID=00000000-0000-4000-8000-000000000001 AULA_ID=00000000-0000-4000-8000-000000000099 k6 run services/attendance-service/perf/k6/attendance-session.js
```

No real student data is included in source code or tests.
