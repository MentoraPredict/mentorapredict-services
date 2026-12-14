# people-service (PEO)

Module B's REST facade and source of truth for people and their institutional profiles. The REST
contract is `libs/contracts/openapi/people-service.yaml`; every business route requires a validated
bearer JWT and an institutional `ADM`, `AUT`, or `SEC` role claim.

## Architecture and data

Java 21 and Spring Boot versions come from the shared `mentora.servicio` convention plugin. The
domain keeps personal attributes as an opaque ciphertext value and does not duplicate them into the
student, teacher, or guardian profiles. The repository stores this value in `persona.datos_cifrados`
(`bytea`). This foundation has no encryption/decryption implementation and cannot verify that bytes
are ciphertext. The PEO contract and approved key-management integration must define the algorithm,
key format, and encryption boundary before any real personal data is accepted; plaintext must not be
passed to the repository.

JWT signature, issuer, expiration, and configured audience are validated. The institutional ID is
read only from the validated `tid` claim and must be a UUID. Authorization reads role codes from the
`roles` claim. Student and representative self-service is unavailable until the identity-to-person
binding and object permissions are agreed. The shared identity and role documents are proposals
that require module review; this API fails closed for all other role codes.

Every table is tenant scoped, with composite tenant keys/foreign keys and forced row-level security.
The JDBC adapter requires `TenantContext` and sets `app.tenant_id` transaction-locally before each
query. A security filter populates `TenantContext` only from the validated token's `tid`; request
parameters and headers cannot override it. IDs are generated through the shared `IdGenerator`
(`UuidV7Generator`).

## Run locally

Start only the isolated PEO PostgreSQL instance and run the service:

```powershell
docker compose up -d people-postgres
./gradlew :services:people-service:bootRun --args="--spring.profiles.active=dev"
```

To use local Keycloak, also run `docker compose --profile keycloak up -d` and provision a local
account with an institutional role. Development defaults use the local realm issuer/JWKS and the
`mentora-api` audience. QA/production require `OIDC_ISSUER_URI`, `OIDC_JWK_SET_URI`, and
`MENTORA_API_AUDIENCE` from the deployment environment.

The local database is published on port 5434 by default. Set `PEO_DB_PORT`, `PEO_DB_NAME`,
`PEO_DB_USER`, `PEO_DB_PASSWORD`, `PEO_DB_MIGRATION_USER`, and `PEO_DB_MIGRATION_PASSWORD` to
override development defaults. QA and production require the database and migration variables
`DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`, and `DB_MIGRATION_PASSWORD` from their
deployment environment; no credentials are committed for those environments.

Health probes are available at `/actuator/health/liveness` and `/actuator/health/readiness`.

Example requests use pre-encrypted Base64 data and a token from the configured issuer:

```powershell
$headers = @{ Authorization = "Bearer $env:PEO_ACCESS_TOKEN" }
$body = @{ datosCifrados = "BASE64_CIPHERTEXT" } | ConvertTo-Json
$persona = Invoke-RestMethod -Method Post -Uri http://localhost:8080/v1/personas -Headers $headers -ContentType 'application/json' -Body $body
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/v1/personas/$($persona.id)" -Headers $headers
$profile = @{ codigoInstitucional = "DEMO-EST-01" } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/v1/personas/$($persona.id)/perfiles/estudiante" -Headers $headers -ContentType 'application/json' -Body $profile
Invoke-RestMethod -Method Get -Uri 'http://localhost:8080/v1/personas?rol=ESTUDIANTE&page=0&size=20' -Headers $headers
$relationship = @{ representanteId = '00000000-0000-7000-8000-000000000001'; tipo = 'TUTOR_LEGAL'; principal = $true } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/v1/personas/$($persona.id)/representantes" -Headers $headers -ContentType 'application/json' -Body $relationship
```

Responses contain only the person UUID, state, and active profile roles; they never return encrypted
personal attributes.

## Eventos

PEO publica en `mp.b.persona.v1` los eventos `EVT-PEO-PersonaRegistrada`,
`EVT-PEO-DatosPersonalesActualizados`, `EVT-PEO-PerfilEstudianteRegistrado` y
`EVT-PEO-PerfilDocenteRegistrado`, `EVT-PEO-PerfilRepresentanteRegistrado` y
`EVT-PEO-VinculoFamiliarRegistrado`.
Los consumidores previstos son las proyecciones institucionales de ENR, ACA y ATT;
ATT ya declara este tópico en su README. Los datos de evento incluyen identificadores,
estado y, para vínculos, el tipo de relación; nunca incluyen nombres, documentos,
fechas de nacimiento ni el bloque cifrado. El contrato de payload está en
[`mp.b.persona.v1.avdl`](../../libs/contracts/avro/mp.b.persona.v1.avdl).

Cada comando que cambia personas, perfiles de estudiante o vínculos inserta el evento
en `outbox_evento` dentro de la misma transacción PostgreSQL. El relay publica usando
`tenantId` como clave Kafka y marca publicado solo tras el ACK del broker. Un error
deja la fila pendiente para el siguiente ciclo. Esto ofrece entrega al menos una vez:
los consumidores deben deduplicar por `id`. El envelope JSON incluye `id`, `tenantId`,
`correlationId`, `tipo`, `agregadoId`, `schemaVersion`, `occurredAt` y `data`. El ID de
correlación hereda `CorrelationContext` cuando existe y usa el ID del evento como fallback.
El contrato común de envelope y el registro de esquemas siguen pendientes en la plataforma.

Configure `KAFKA_BOOTSTRAP_SERVERS` (localmente `localhost:9092`) y
`PEO_EVENT_RELAY_DELAY_MS` para el intervalo de reintento.

## Identity integration status

The Identity registration projection is not yet integrated. Identity consumes
`EVT-PEO-PersonaRegistroActualizado` with `personId`, a positive `revision`, and
`registered`, using the CloudEvents fields and the `institutionId:personId` Kafka key
described in `libs/contracts/identity/account-events-v1.md`. PEO currently publishes
other event types with its own envelope and a `tenantId` key; it does not publish that
snapshot. Therefore PEO registrations do not populate Identity's people projection or
unlock Identity account creation. A versioned producer, backfill and end-to-end contract
verification are needed before relying on this flow in QA.

## Verification

```powershell
./gradlew :services:people-service:test
./gradlew :services:people-service:integrationTest
./gradlew :services:people-service:check
```

Integration tests start PostgreSQL 17 with separate migration and application roles using
Testcontainers. Docker must be running.


## Candidate ACA gRPC client (MPC-568)

`peo.academia.grpc.enabled` defaults to `false`. The application port and client cover the 21 candidate ACA RPCs without implementing academic business rules. Requests and responses preserve int64 versions, optional-field presence, pagination and tokens. ACA's proto README still describes adapters as future work although ACA now contains candidate server adapters; approval and wire compatibility remain unresolved. Existing proto signatures were not changed.

Enabling requires `peo.academia.grpc.host`, `port`, `ca-certificate` (PEM trust anchor), a positive `deadline-ms`, and an externally supplied `academiaCredentials` CallCredentials bean. No such credential provider is included: MPC-557 must approve service identity, delegation, tenant and permissions before it exists. TLS hostname verification remains enabled. ACA must separately approve and configure its authorization policy, TLS identity, and reachable listener. Do not enable this integration in QA or production until those dependencies and end-to-end security tests are complete.

Remote gRPC failures are mapped to sanitized port failures; internal status details and tokens are not exposed. The client does not automatically retry writes. This task adds in-process directed tests, not evidence of TLS, real authentication, RLS or network integration.


## Candidate academic REST facade (MPC-570)

The facade is disabled by default (`peo.academia.rest.enabled=false`). Even if the property is enabled and an `AcademiaPort` is available, every academic method is explicitly denied: the existing person roles must not grant academic permissions. Enabling the property without a port fails startup. Do not remove this denial until MPC-557 approves and implements method-level permissions, trusted tenant membership, token delegation and cross-service credentials. The REST controllers do not implement academic domain rules.

Before real PEO?ACA E2E, agree the REST and Protobuf contracts, implement the reviewed authorization policy and credential provider, provision private networking and TLS trust, configure independent databases and migrations, then verify all 21 routes, invalid/expired JWTs, cross-tenant denial, role permissions, token pagination, concurrent versions, deadlines, errors and recovery. In-process controller tests do not establish these integration guarantees.
