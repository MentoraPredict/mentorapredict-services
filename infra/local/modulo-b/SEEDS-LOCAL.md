# MPC-573: local inspection and synthetic data

## Confirmed local evidence

The user confirmed a real local execution with 22 Identity migrations, four PEO
migrations and six ACA migrations. The independent application roles were
reported without BYPASSRLS. Four synthetic ACA records were created. Identity
authentication with TOTP and strict TLS succeeded, and PEO v2 registration and
update succeeded. The stored envelope header and its change on update were
observed; inspecting the header and fingerprint does **not** authenticate the
ciphertext or establish successful decryption.

Commands for inspection and the ACA fixture follow below. For the PEO v2 HTTPS
setup and the Identity-authenticated synthetic registration/update procedure,
use [PEO-HTTPS-LOCAL.md](PEO-HTTPS-LOCAL.md). That procedure creates a persistent
synthetic person; it does not delete existing data. These observations do not
establish representative k6 load, all RLS policies or cross-service integration.

MPC-576 remains open: v2 is a candidate contract; AWS KMS integration and a
reviewed recovery process for an uncertain or lost usage counter are pending.
Do not reset or restore a counter independently of its key. Preserve historical
opaque records and do not claim they are authenticated ciphertext. See
[CRYPTO-LOCAL.md](CRYPTO-LOCAL.md) for key limits, rotation and current recovery
constraints.

These commands target the running local Compose projects and must be run from
the repository root in PowerShell. They do not create or rotate roles. The
administrator checks are read-only reports: review the role attributes,
memberships, owners, grants, RLS policies and migration results; they are not
an automatic security certification. Expected application roles are non-owner,
NOSUPERUSER, NOCREATEDB, NOCREATEROLE, NOREPLICATION and NOBYPASSRLS; inspect
the actual role memberships and grants, including column-level grants and
SECURITY DEFINER functions. Identity's `idn.installation` is deliberately not
tenant-RLS protected. Flyway's application role should not have write access.

```powershell
Get-Content -Raw infra/local/modulo-b/verify-local-database.sql | docker compose -f compose.yml exec -T identity-postgres psql -X -U identity_local_admin -d identity -v app_role=idn_app -v migrator_role=idn_migrator
Get-Content -Raw infra/local/modulo-b/verify-local-database.sql | docker compose -f compose.yml exec -T people-postgres psql -X -U peo_local_admin -d people -v app_role=peo_app -v migrator_role=peo_migrator
Get-Content -Raw infra/local/modulo-b/verify-local-database.sql | docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca exec -T academic-postgres psql -X -U academic_local_admin -d academic -v app_role=aca_app -v migrator_role=aca_migrator
```

PEO's original PostgreSQL initialization grants the migrator schema creation;
inspect actual database and table ownership rather than assuming it matches ACA.
The report includes Flyway history, not checksum validation against source.
RLS flags and policy definitions do not prove request-level tenant propagation.
The existing `verify-aca-rls.sql` has write attempts inside rolled-back
transactions and assumes two fixed fixture tenants: run it only against a
separate isolated database seeded using `seed-aca.sql`, not this installation.

## ACA seed for the Identity installation

The existing `seed-aca-tenant.sql` creates one synthetic period, level, course
and group with stable IDs. It uses transaction-local tenant context and `ON
CONFLICT DO NOTHING`; reruns do not update existing data. A conflicting existing
ID or code may prevent an intended row from being inserted, so inspect the
results before load tests. No users, personal data, enrollments or schedules
are created. These data are a small functional fixture, not a k6 load dataset.

First set `PGPASSWORD` privately to the existing `aca_app` password. The tenant
is read from Identity's authoritative singleton, not invented. Only run against
the local installation:

```powershell
$tenant = (docker compose -f compose.yml exec -T identity-postgres psql -X -U identity_local_admin -d identity -At -v ON_ERROR_STOP=1 -c "SELECT institution_id FROM idn.installation WHERE singleton")
if ($LASTEXITCODE -ne 0 -or $tenant -notmatch '^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$') { throw 'Identity tenant unavailable or invalid' }
$env:MPC573_ALLOW_SEED = 'local'
$seed = (Get-Content -Raw infra/local/modulo-b/seed-aca-installation-check.sql) + "`n" + (Get-Content -Raw infra/local/modulo-b/seed-aca-tenant.sql)
$seed | docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca exec -T -e PGPASSWORD -e MPC573_ALLOW_SEED academic-postgres psql -X -h 127.0.0.1 -U aca_app -d academic -v "tenant=$tenant"
if ($LASTEXITCODE -ne 0) { throw 'ACA seed failed' }
Remove-Item Env:MPC573_ALLOW_SEED
```

The SQL role check and opt-in are safeguards, not proof the target is local;
the operator must verify the selected Docker context and database. Preserve
credentials privately and clear `PGPASSWORD` after use. The group capacity is
30; load tests must respect the actual business rules and not assume inserts
created outbox events.

With `PGPASSWORD` still set for `aca_app`, this read-only check verifies that
the period table hides rows without tenant context and hides other tenant IDs
with the installation context. It does not test denied writes:

```powershell
Get-Content -Raw infra/local/modulo-b/verify-tenant-rls.sql | docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca exec -T -e PGPASSWORD academic-postgres psql -X -h 127.0.0.1 -U aca_app -d academic -v "tenant=$tenant" -v table_name=periodo_academico
```

## PEO

For local synthetic data, use the candidate v2 API procedure linked above; do
not insert PEO people directly with SQL or use the candidate for real personal
data without an approved encryption format, producer and key lifecycle. Base64
and arbitrary bytes do not satisfy that requirement. To inspect only counts of
already existing data for the same tenant, set
`PGPASSWORD` privately to the `peo_app` password and run:

```powershell
Get-Content -Raw infra/local/modulo-b/verify-tenant-counts.sql | docker compose -f compose.yml exec -T -e PGPASSWORD people-postgres psql -X -h 127.0.0.1 -U peo_app -d people -v "tenant=$tenant"
Get-Content -Raw infra/local/modulo-b/verify-tenant-rls.sql | docker compose -f compose.yml exec -T -e PGPASSWORD people-postgres psql -X -h 127.0.0.1 -U peo_app -d people -v "tenant=$tenant" -v table_name=persona
```

The confirmed PEO v2 API workflow uses Identity authentication and creates a
synthetic person; the ACA SQL fixture bypasses APIs. Representative k6 volumes,
cross-service integration and event delivery remain unverified.
