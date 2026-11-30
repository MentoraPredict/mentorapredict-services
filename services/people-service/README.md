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

## Verification

```powershell
./gradlew :services:people-service:test
./gradlew :services:people-service:integrationTest
./gradlew :services:people-service:check
```

Integration tests start PostgreSQL 17 with separate migration and application roles using
Testcontainers. Docker must be running.
