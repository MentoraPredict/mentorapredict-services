# audit-service

Keeps the evidence of who accessed or changed personal data, and when. The records only get
added: nothing updates or deletes them, and they are kept at least five years. The service
records and raises alerts; it never blocks or authorizes an access.

Contracts: [`audit-service.yaml`](../../libs/contracts/openapi/audit-service.yaml) (REST) and
[audit record events v1](../../libs/contracts/audit/audit-record-events-v1.md) (topic
`mp.audit.registro.v1`). Work is tracked in MPC-708.

## Status

Stages 1 to 3 are implemented (MPC-709 to MPC-717): record table and hash chain, ingestion, query
API, signed checkpoints and alerts. So are the access reports, the register of breaches and the alert
of support access (MPC-349, MPC-353, MPC-360). The unit tests and the integration tests on PostgreSQL and on a
Kafka broker pass. See "Known limits".

## What it does

- **Ingestion.** When `mentora.events.enabled` is true, it reads `mp.audit.registro.v1` and the
  business topics `mp.a.usuario.v1`, `mp.a.modulo.v1` and `mp.a.institucion.v1`. Records of the
  audit topic are stored as reported; the translators in `application.translation` turn the
  business events that exist today into derived records (user created, sessions revoked, roles and
  direct permissions changed, module activated or deactivated, parameter changed). Changes of roles,
  permissions, modules and parameters keep the value before and after.
  A message it cannot read is counted in `aud.rejected_message` (without its content) and logged as
  an error. Only the producers in `mentora.audit.producers` are accepted. A repeated event id is
  stored once.
- **Queries.** `GET /v1/audit-records` and `/v1/audit-records/{id}`, only for the role `ADM` of the
  institution in the token (`tid`). Every query is itself recorded as an access to `AUDIT_LOG`
  before it is answered; if that cannot be recorded, the query fails.
- **Access reports.** `GET /v1/access-reports` tells who accessed one resource by role, without
  naming anybody. Role `ADM`.
- **Breaches.** `POST /v1/breaches` registers a breach and fixes the list of the data it reached;
  `GET /v1/breaches` and `/v1/breaches/{breachId}` read them. Roles `ADM` or `AUT`. A breach keeps
  its deadline of 24 hours to notify; the notice to the people concerned is not sent from here.
- **Permissions.** Every route above is also closed to whoever was denied `aud.log.read` in
  identity-service, and when the denials cannot be known the route is closed.
- **Integrity.** Each institution has a hash chain computed by the database. A job signs a
  checkpoint (Ed25519) over what was stored since the last one, but only when that range verifies.
  `POST /v1/integrity-verifications` checks the chain and the checkpoints on demand; a job checks
  them every hour.
- **Alerts.** A job looks for unusual access volume, gaps in the sequence of a producer, silent
  producers and integrity failures. An access reported with `supportAccess` raises an alert as soon
  as it arrives, one per person and day. The alert is saved together with its event in
  `aud.alert_outbox`, and a relay publishes it to `mp.audit.anomalia.v1`. Alerts block nothing.

## Checkpoint keys

The private key is a PKCS#8 PEM file outside the repository and the database. The public keys are
files named `<keyId>.pub` in one directory, so old checkpoints still verify after a rotation.

```powershell
openssl genpkey -algorithm ED25519 -out audit-signing-2026-12.pem
openssl pkey -in audit-signing-2026-12.pem -pubout -out keys/audit-signing-2026-12.pub
```

Set `AUD_SIGNING_KEY_FILE`, `AUD_SIGNING_KEY_ID` (`audit-signing-2026-12` here), `AUD_PUBLIC_KEYS_DIR`
and `AUD_JOBS_ENABLED=true`. With the `dev` profile and no key file, a key that lasts as long as the
process is used.

Where secrets arrive as variables, as in ECS, give the PEM text instead: `AUD_SIGNING_KEY` and
`AUD_SIGNING_PUBLIC_KEY`. Only the current public key arrives this way, so rotating the key there
is not possible yet without losing the verification of the older checkpoints.

## Configuration

| Variable | What it does |
| --- | --- |
| `AUD_EVENTS_ENABLED` | Reads and publishes events (needs `AUD_KAFKA_BOOTSTRAP_SERVERS`) |
| `AUD_JOBS_ENABLED` | Runs the sealing, verification and detection jobs |
| `AUD_TOKEN_ISSUER`, `AUD_TOKEN_JWKS_URI`, `AUD_TOKEN_AUDIENCE` | Keycloak tokens the API accepts |
| `AUD_IDENTITY_ISSUER`, `AUD_IDENTITY_JWKS_URI` | Tokens that identity-service signs (default keys: `<issuer>/oauth2/jwks`) |
| `MENTORA_PERMISSIONS_IDENTITY_URL` | Where identity-service is asked for the denials of each user. Without it only the roles of the token decide |
| `AUD_SIGNING_KEY_FILE`, `AUD_SIGNING_KEY_ID`, `AUD_PUBLIC_KEYS_DIR` | Checkpoint keys |
| `AUD_SIGNING_KEY`, `AUD_SIGNING_PUBLIC_KEY` | The current keys as PEM text, used instead of the files |

## Known limits

- The routes are opened by role (`ADM`, `AUT`); a permission of identity-service only takes access away.
- Derived records have the actor `SYSTEM` unless the envelope has the `actor` extension. Changes of
  permissions and parameters carry it; module activations, user creation and session revocation do
  not yet.
- A database owner can still disable the triggers; the signed checkpoints are what reveals it.
- The topic `mp.audit.anomalia.v1` was named here and is not yet in the contracts.

## The record table

`aud.audit_record` holds one row per access or change, with `tenant_id` and row-level security like
the other services. The database itself guarantees what the service promises:

- **A chain per institution.** An insert trigger gives each record its `number` (from 1, no gaps),
  the `previous_hash` of the last record and its own `hash` (SHA-256 over the previous hash and every
  column; `aud.record_hash` is the single definition, and verification uses it too). Whatever the
  caller sends for those columns, and for `recorded_at`, is replaced.
- **One writer per chain.** The trigger locks the row of the institution in `aud.chain_head`, so
  records of one institution are written one at a time. A batch inside one transaction is cheaper
  than many single inserts; measure before changing anything else.
- **No repeats.** A record whose id is already stored is dropped without touching the chain, and the
  insert reports zero rows.
- **Append-only.** `aud_app` can only `SELECT` and `INSERT`. Triggers also refuse `UPDATE`, `DELETE`
  and `TRUNCATE` with SQLSTATE `AUD01`, even for the owner, and write a line to the database log.
  Whoever owns the table can still drop a trigger: the signed checkpoints (MPC-715) and a separate
  migration role that is only used when deploying are what cover that.
- **No personal data.** Only identifiers and metadata; `details` (JSONB) carries what each source
  adds, and `schema_version` says its shape.

The integration test `AuditRecordChainIT` covers all of this against a real PostgreSQL. It needs
Docker, so it runs with `integrationTest` and not with `build`.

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

## Deployment

The delivery of QA and production creates its database (`63-audit-data`), its secrets, its image,
the service behind the internal ALB and the address of Kafka that turns the events on, both here and
in the services it records. It accepts only the tokens of identity-service there. See
[DEPLOY.md](../../.github/DEPLOY.md). It has not been applied yet.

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
.\gradlew.bat :services:audit-service:integrationTest
```

`AuditRecordChainIT` checks the table, the triggers and the roles with plain JDBC; `AuditServiceIT`
starts the whole service on PostgreSQL and checks ingestion, queries, checkpoints, tampering and
alerts.
