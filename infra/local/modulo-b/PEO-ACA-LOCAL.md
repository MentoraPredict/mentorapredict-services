# Synthetic-only PEO–ACA candidate

The user confirmed a successful local `Test-Mpc574Academic`: an Identity-issued
JWT passed through PEO over HTTPS to ACA over gRPC/TLS and returned one academic
period. This is positive-path evidence for that installation; it does not prove
negative security cases, production authorization or readiness of CI.

## Confirmed validation

The user confirmed 258 passing tests across Windows and Linux: PEO had 82 unit
and 38 integration tests; ACA had 57 unit and 81 integration tests. Quality Gates
passed, as did nine Python smoke-script tests. The four `CifradoPersonalTest`
cases were skipped on Windows because its temporary filesystem did not provide
the POSIX attribute view; all four subsequently passed on Ubuntu 24.04 using an
isolated copy. These numbers include those four Linux results rather than counting
the Windows skips as passes. The Identity–PEO–ACA positive integration was also
confirmed with a real Identity JWT.

To repeat the four tests in Ubuntu/WSL, use JDK 21 and an isolated copy of the
repository, preserving existing workspaces and volumes. From that copy in WSL:

```bash
bash ./gradlew :services:people-service:test --tests 'ec.edu.mentora.peo.infrastructure.crypto.CifradoPersonalTest' --no-build-cache --rerun-tasks
```

Use a Linux POSIX-capable temporary directory, normally `/tmp`, and verify the
test XML reports four tests, zero failures, zero errors and zero skips. The WSL
command is a reproducible procedure, not a claim that this assistant executed it.
The CI image smoke checks isolated service readiness and database initialization;
the nine Python tests do not demonstrate an actual CI Docker run. The local
academic policy and JWT delegation remain synthetic-only candidates; KMS, key and
counter recovery, revocation, institution-state checks, mTLS, load validation and
production authorization remain pending. Header inspection alone does not prove
ciphertext authenticity.

This integration is disabled unless the separate overlays and `local-synthetic`
profile are selected. The local candidate forwards the already authenticated
user JWT over server-authenticated TLS. ACA independently validates signature,
issuer, audience and required claims, derives the tenant from that JWT, and
permits only `ListPeriods`, `GetPeriod` and `GetAcademicStructure` for one
explicit tenant, one explicit subject and role ADM. PEO independently restricts
the corresponding REST methods; all writes and other methods are denied. This
is not an approved production delegation, service identity or permission policy.
Do not use it with real personal data or QA/production profiles.

## Prerequisites and unresolved work

Identity's existing tokens have an HTTP issuer. In the explicitly enabled
`local-synthetic` policy only, ACA accepts an exact `http://localhost:<port>`
issuer while still requiring an HTTPS JWKS endpoint; it validates the actual
issuer claim without rewriting it. Outside that profile ACA requires HTTPS for
both. The optional `compose.modulo-b.identity-https.yml` changes Identity's
transport to HTTPS without changing its issuer or signing keys. Clients expecting
HTTP must be reconfigured. The dot-sourced PowerShell script below creates and
reuses separate persistent volumes for Identity TLS, ACA TLS and the public CA
truststore. It signs with the existing PEO CA key without exporting it, validates
the certificate chain and extensions, and assigns file ownership to UID 10001.
It also verifies an Identity administrator's RS256 JWT against its JWKS, checks
issuer, expiry, audience and role, and matches the tenant against Identity's
installation. The subject and tenant are then set for the local policy.

The script must be dot-sourced in the same PowerShell terminal as Compose. It
prompts for an activated Identity emergency administrator and TOTP; a new TOTP
is needed for the functional check. It sets the `B_*` variables in that process
without writing them to the repository. PKI initialization is idempotent when
complete; partial state fails closed and requires investigation, not deletion.
The PEO AES key, existing CA/certificates, counters and volumes are preserved.
Identity's image and initial PEO CA must already exist, and the current Identity
and database containers must be running. The truststore password is supplied via
the local container environment and Java process arguments, so restrict access
to the local Docker daemon and process inspection. It is not put in `JAVA_TOOL_OPTIONS`,
which the JVM prints on startup.

From the repository root, after authorization for Docker and Gradle:

```powershell
. .\infra\local\modulo-b\Prepare-Mpc574.ps1
docker compose -f compose.yml -f compose.modulo-b.shared.yml -f compose.modulo-b.identity-https.yml config --quiet
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml -f compose.modulo-b.aca.yml -f compose.modulo-b.integracion-local.yml --profile modulo-b-core config --quiet
.\gradlew.bat :services:people-service:test --tests "*PoliticaAcademicaPeoTest" --tests "*AcademicoSeguridadTest" :services:academic-service:test --tests "*PoliticaAcademicaLocalTest" --tests "*SeguridadJwtAcademicaTest"
docker build -f services/people-service/Dockerfile -t mentorapredict/people-service:local .
docker build -f services/academic-service/Dockerfile -t mentorapredict/academic-service:local .
docker compose -f compose.yml -f compose.modulo-b.shared.yml -f compose.modulo-b.identity-https.yml up -d --wait identity-service
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml -f compose.modulo-b.aca.yml -f compose.modulo-b.integracion-local.yml --profile modulo-b-core up -d --wait
Test-Mpc574Academic
```

ACA's existing HTTP readiness checks the database and process startup; it does
not prove an authenticated gRPC call or Identity JWKS reachability. PEO readiness
is HTTPS. The previous `verify-peo-v2.py` uses Identity over HTTP and is not
compatible with the HTTPS Identity overlay. `Test-Mpc574Academic` signs in again
over HTTPS and calls PEO's `/v1/academico/periodos` without printing the JWT.
The PKI helper has no network access; HTTPS requests originate on the host. The
test verifies certificate chain and hostname with the public CA, reports the
failing stage and HTTP status or TLS verification code, and validates the JWT
signature and issuer. Reload the script by dot-sourcing it, then use a fresh
TOTP for each subsequent sign-in. Do not retry repeatedly after an HTTP 401;
check the account and current code to avoid a lockout.
Test denied methods, wrong tenant and subject, invalid/expired JWT, missing
credentials and invalid TLS as well as the successful path before relying on it.

Directed unit tests, after Gradle authorization:

```powershell
.\gradlew.bat :services:people-service:test --tests "*PoliticaAcademicaPeoTest" --tests "*AcademicoSeguridadTest" :services:academic-service:test --tests "*PoliticaAcademicaLocalTest" --tests "*SeguridadJwtAcademicaTest"
```

The image smoke test is designed to use ephemeral CI-only PostgreSQL and an ACA
synthetic fixture; it does not start Identity or prove end-to-end JWT, TLS or
PEO–ACA communication. The local successful integration does not establish a
successful CI Docker smoke execution. An approved audience and delegation design
remain unresolved.
