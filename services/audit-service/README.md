# audit-service

Keeps the evidence of who accessed or changed personal data, and when. The records only get
added: nothing updates or deletes them, and they are kept at least five years. The service
records and raises alerts; it never blocks or authorizes an access.

Contracts: [`audit-service.yaml`](../../libs/contracts/openapi/audit-service.yaml) (REST) and
[audit record events v1](../../libs/contracts/audit/audit-record-events-v1.md) (topic
`mp.audit.registro.v1`). Work is tracked in MPC-708.

## Status

Only the base exists (MPC-710): the application, a schema, the probes and the architecture
tests. Every route except the health probes answers 401. Ingestion, the immutable table, the
query API, the checkpoints and the alerts come with MPC-711 to MPC-716.

## Packages

The service has no `package-info.java`: NullAway checks everything under `ec.edu.mentora.aud`
(see `build.gradle.kts`). The layers follow the shared hexagonal rules.

| Package (under `ec.edu.mentora.aud`) | What it holds |
| --- | --- |
| `domain` | The model and its rules, without frameworks |
| `application.port.in` | Input ports: the use cases the service offers |
| `application.port.out` | Output ports: what the service needs from outside (database, signing key) |
| `infrastructure` | PostgreSQL, Kafka and signing adapters, and the wiring of the use cases |
| `interfaces.rest` | The HTTP API; the generated interfaces and models are in `interfaces.rest.api` and `interfaces.rest.model` |
| `interfaces.security` | Authentication and authorization of the requests |
| `interfaces.events` | What the service does when a record arrives |

## Run locally

Requirements: JDK 21 and a running Docker Desktop. From the repository root:

```powershell
docker compose up -d audit-postgres
.\gradlew.bat :services:audit-service:bootRun --args="--spring.profiles.active=dev"
```

Then check `http://localhost:8080/actuator/health`. The local database uses its own volume; its host
port is `5436` by default (`AUDIT_DB_PORT` in `.env` changes it). With the whole service in Compose,
`docker compose up -d --build audit-service` publishes it on `8101` (`AUDIT_PORT`).

Flyway connects as `aud_migrator` and prepares the `aud` schema; the application connects as
`aud_app` and cannot create objects or bypass row security. The local passwords are only for
development. QA and production supply `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER` and
`DB_MIGRATION_PASSWORD` through their environment; `DB_MIGRATION_URL` is optional. Do not commit real
credentials.

## Tests

```powershell
.\gradlew.bat :services:audit-service:build
```
