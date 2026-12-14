# Identity, PEO and ACA locally

The shared project owns Identity, `people-postgres`, Keycloak and Kafka. The B project
uses its external network and a separate persistent PostgreSQL instance for ACA.
Neither project removes data during startup. Set private environment variables
`PEO_DB_PASSWORD`, `PEO_DB_MIGRATION_PASSWORD`, `ACA_DB_ADMIN_PASSWORD`,
`ACA_DB_PASSWORD`, and `ACA_DB_MIGRATION_PASSWORD` before starting. PEO credentials
must match the existing `people-postgres` roles; its initialization runs only on a
new volume. Do not delete existing volumes to change credentials.

## Observed local execution

The user confirmed an actual local run: Identity, PEO and ACA returned `UP`;
PostgreSQL and Kafka were healthy; the shared network was available; ACA applied
six migrations; and PEO started after a safe rotation of existing credentials.
These results do not establish JWT, event delivery, gRPC or CI integration.

Subsequently, the user confirmed Identity authentication with TOTP, strict TLS,
and PEO v2 synthetic registration and update. The envelope header and change
were observed, but those checks do not authenticate ciphertext. Consolidated
MPC-573 evidence and remaining MPC-576 work are in [SEEDS-LOCAL.md](SEEDS-LOCAL.md).
Event delivery, gRPC and CI integration remain unverified.

## Recover existing PEO credentials

The initialization scripts do not update roles in an existing PostgreSQL volume.
If the credentials for `peo_app` or `peo_migrator` are lost or do not match,
connect interactively to `people-postgres` using an authorized PostgreSQL
administrator and `psql`, then use the psql password prompt for each affected role:

```text
\password peo_app
\password peo_migrator
```

Enter each new password at the prompt; do not place it in SQL, command arguments,
logs or version control. Update `PEO_DB_PASSWORD` and/or
`PEO_DB_MIGRATION_PASSWORD` privately to match, then recreate only the PEO
application container so it receives the updated environment. Coordinate any
other consumers of those roles before rotation. Preserve the database volume.

For a **new empty** ACA database, set `ACA_FLYWAY_LOCATIONS` to
`classpath:db/aca-fresh,classpath:db/aca-common`. Do not change Flyway locations
for an existing history without an approved migration strategy. Start the shared
project and the ACA database first, then explicitly provision ACA's database and
roles with the existing SQL. The following uses PowerShell and passes passwords
through process environment variables; never put their values in the repository:

```powershell
docker compose -f compose.yml -f compose.modulo-b.shared.yml up -d --wait identity-service people-postgres kafka
docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca up -d --wait academic-postgres
$env:MPC573_APP_PASSWORD = $env:ACA_DB_PASSWORD
$env:MPC573_MIGRATOR_PASSWORD = $env:ACA_DB_MIGRATION_PASSWORD
$acaDb = docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca ps -q academic-postgres
Get-Content -Raw infra/local/modulo-b/provision-database.sql | docker exec -i -e MPC573_APP_PASSWORD -e MPC573_MIGRATOR_PASSWORD $acaDb psql -X -U academic_local_admin -d postgres -v db_name=academic -v app_role=aca_app -v migrator_role=aca_migrator
Remove-Item Env:MPC573_APP_PASSWORD, Env:MPC573_MIGRATOR_PASSWORD
```

Stop if provisioning fails. Existing roles keep their passwords; existing databases
with unexpected ownership are rejected. Provisioning is separate from Compose
readiness: PostgreSQL being healthy does not establish that roles exist.

```powershell
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.aca.yml --profile modulo-b-core config --quiet
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.aca.yml --profile modulo-b-core up -d --wait
Invoke-RestMethod http://127.0.0.1:8082/actuator/health/readiness
Invoke-RestMethod http://127.0.0.1:8083/actuator/health/readiness
```

The broker overlay changes its advertised listeners and can recreate an existing
Kafka container; coordinate this before applying it. Identity's own tokens use
`http://localhost:8081` and `http://identity-service:8080/oauth2/jwks` by default;
if `IDENTITY_PORT` or `IDN_ISSUER` changes, set `B_OIDC_ISSUER_URI` to the exact
token issuer. PEO accepts a single issuer. To use Keycloak tokens instead, start
Keycloak and configure `B_OIDC_ISSUER_URI` and `B_OIDC_JWK_SET_URI` to match its
issuer and reachable keys. Validate real token claims and audience.

PEO's relay is explicitly off because the cross-service event contract is not
validated; ACA's relay remains off by default. PEO–ACA gRPC is not enabled:
ACA requires HTTPS issuer/JWKS, a TLS server certificate and key, cursor HMAC
key and a `PoliticaAutorizacionAcademica` implementation; PEO needs a trusted
CA and `academiaCredentials`. The existing local Identity endpoint is HTTP and
the policy and credentials providers are absent. Supply reviewed providers and
trusted certificates before enabling gRPC; no plaintext or permissive policy is
an acceptable substitute. Health checks cover HTTP readiness and database, not
JWT, Kafka delivery or gRPC.

CI's image selector finds the new service Dockerfiles, but its smoke test loads
only `compose.yml` and expects a published port there. Update CI to create an
isolated shared project and B project, provision ACA, and test both with these
Compose files before claiming CI compatibility. The existing smoke test removes
its own volumes; never point it at a developer's persistent projects.
