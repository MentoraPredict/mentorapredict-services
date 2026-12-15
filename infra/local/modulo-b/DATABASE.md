# Module B local persistence (MPC-573)

Status: local infrastructure and isolated validation; **not ready for shared provisioning until ACA's migration grant is reconciled**. This is not a production provisioning system. No data or objects from Modules A or C were changed.

## Design and limitations

Module A's local setup creates separate migration and non-superuser application roles. Module C's `db-init.sql` creates its database and gives the existing shared roles schema access. Here each service instead has its own database and separate login roles. Database owner and public-schema owner are the service's migrator. `PUBLIC` cannot connect to the B databases and cannot create in their public schemas. The application role gets schema usage; tables and sequences are **not** granted by default. Service migrations grant the intended privileges. PostgreSQL roles are cluster-wide: this script cannot revoke PUBLIC access on other teams' databases, so it does not prove that B roles cannot connect to every non-B database. Coordinate cluster-wide isolation with its owners.

| Service | Database | Application role | Migration / owner role |
| --- | --- | --- | --- |
| PEO | people | peo_app | peo_migrator |
| ACA | academic | aca_app | aca_migrator |
| ADM | admissions | adm_app | adm_migrator |
| ENR | enrollment | enr_app | enr_migrator |
| SCH | schedule | sch_app | sch_migrator |
| MSG | messaging | msg_app | msg_migrator |
| FAM | family_engagement | fam_app | fam_migrator |
| WEL | wellbeing | wel_app | wel_migrator |
| CNV | coexistence | cnv_app | cnv_migrator |
| DOC | official_document | doc_app | doc_migrator |

The eight skeleton databases are empty: no business tables or speculative migrations. Names are fixed by `provision.ps1`; keep the PEO/ACA database and role defaults in Compose unless provisioning is extended and reviewed. Password environment variables are `<CODE>_DB_PASSWORD` and `<CODE>_DB_MIGRATION_PASSWORD`, for all ten codes. Set each to a nonempty local-only value through a private process environment; never commit them. Existing roles are not assigned new passwords on re-run. If the supplied password differs from an existing one, authentication fails; handle rotation separately with the role owner. Existing privileged roles or memberships are rejected. An existing database with a different owner is rejected. Each database is processed separately because `CREATE DATABASE` cannot run in a transaction: a failure can leave earlier databases provisioned. Inspect and correct the problem before re-running. No data is deleted.

PEO V1–V3 explicitly grant `peo_app`, and its V3 defines privileged outbox functions owned by `peo_migrator`. ACA V1 instead hardcodes a grant to `svc_app`, an existing shared role in some environments, and never grants `aca_app`. **Do not create or change `svc_app` on the shared instance as a workaround.** The ACA owner must reconcile MPC-485 with the independent-role requirement before shared use. After a successfully reconciled ACA migration, `grant-aca-app.sql`, executed by the owner `aca_migrator`, grants DML only on ACA's four known tables to `aca_app`; it does not grant Flyway history or future tables. Review this grant with ACA's owner. The existing migration's grant to `svc_app` also needs review even if CONNECT is revoked from PUBLIC on `academic`.

## Running locally

Use a PostgreSQL 17 container already authorized for Module B. Do not test an unreviewed script against a shared data volume. `provision.ps1` runs `psql` through `docker exec`, works against an existing initialized volume and needs a cluster administrator solely for provisioning. This example assumes the 20 password variables were privately set in the current process and that the container permits the selected administrator to use local `psql`:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File infra/local/modulo-b/provision.ps1 -PostgresContainer <postgres-container> -AdminUser <admin-user>
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml --profile peo up -d --pull never
docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca up -d --pull never
```

The execution-policy override is limited to that PowerShell process. Do not pass credentials as command arguments. Spring and Flyway receive the service variables from Compose. Ensure the actual database host, credentials, roles and permissions match before starting services. Set `PEO_IMAGE` and/or `ACA_IMAGE` to images built from the intended integrated revision, as described in [README.md](README.md).

For a new, empty isolated ACA database using `ACA_FLYWAY_LOCATIONS=classpath:db/aca-fresh`, the migrations grant the four tables to `aca_app`; the additional grant below is unnecessary. For other histories, an owner must first agree a migration and permissions strategy. The optional synthetic seed commands require private `PGPASSWORD` in the caller's process and an authorized isolated PostgreSQL container:

```powershell
# Only after owner approval where an additional grant is necessary:
# Get-Content -Raw infra/local/modulo-b/grant-aca-app.sql | docker exec -i -e PGPASSWORD <postgres-container> psql -X -h 127.0.0.1 -U aca_migrator -d academic -v ON_ERROR_STOP=1
docker cp infra/local/modulo-b/seed-aca.sql <postgres-container>:/tmp/seed-aca.sql
docker cp infra/local/modulo-b/seed-aca-tenant.sql <postgres-container>:/tmp/seed-aca-tenant.sql
$env:MPC573_ALLOW_SEED = 'local'
# Change PGPASSWORD privately to the local aca_app password before running this command.
docker exec -e PGPASSWORD -e MPC573_ALLOW_SEED <postgres-container> psql -X -h 127.0.0.1 -U aca_app -d academic -f /tmp/seed-aca.sql
```

Seeds are explicit opt-in, require `academic` and `aca_app`, use two fixed fictitious tenants and only academic labels. The tenant is set transaction-locally and inserts use `ON CONFLICT DO NOTHING`; they never update existing rows. They are not migrations and must not be run in QA or production. They do not create enrollment or schedules. PEO seeds are blocked: `datos_cifrados` must contain legitimately encrypted data and no approved local encryption method was established; arbitrary bytes or plaintext would be misleading. No personal data are supplied.

## Actual isolated validation

PostgreSQL 17 Alpine ran in `mpc573-postgres-validation` on the dedicated test network, with fictitious test-only credentials. No shared PostgreSQL data was accessed. Source commits: PEO `3c5ad0aafc4c7e4b0e3c0c0ae7e14ecb22d08ac5`, ACA `72f5fd148701ea1c2dbb19cb22b344e17fc9c1a5`; images were built in MPC-571 from these commits. Ten databases and twenty login roles were created. Re-running provisioning after seed insertion preserved the seeded rows. The first development run failed on a boolean cast and was corrected before these results; initial PowerShell invocation was blocked by local script policy and the process-only override worked.

Historically, PEO Flyway applied V1–V3 successfully, but the application failed startup due to a missing `TenantContextFilter` bean. The integrated code now declares the bean; rerun startup and tests before drawing conclusions. ACA initially failed V1 because `svc_app` did not exist. A **NOLOGIN fixture role created only in the isolated cluster** allowed ACA V1–V2 to run; the service became healthy. The owner then ran `grant-aca-app.sql` and `aca_app` inserted two sets of four academic records. Re-running seeds inserted zero duplicates. This fixture does not resolve the shared migration conflict or authorize changing other teams' roles. The integrated `classpath:db/aca-fresh` location targets `aca_app` for new, empty databases only; it is not a migration strategy for existing Flyway histories.

All twenty roles authenticated to their own databases. `peo_app` could not connect to `academic`, and `aca_app` could not connect to `people` (PostgreSQL denied CONNECT); `peo_app` could not create a table in its own public schema (SQLSTATE `42501`). The four priority roles were verified NOSUPERUSER, NOCREATEDB, NOCREATEROLE and NOBYPASSRLS. All four ACA domain tables had ENABLE and FORCE RLS. `verify-aca-rls.sql`, run as `aca_app`, confirmed tenant A/B visibility, zero updates to B from A, rejected B insertion from A (`42501`), no visibility when context was empty and rejection of a cross-tenant course reference (`23503`). It rolls back attempted modifications. Run it only on an isolated database seeded as above; it expects exactly one period per tenant. The application role itself can set `app.tenant_id`, so this RLS mechanism does not authenticate a tenant against a hostile holder of the database credentials. It tests the SQL context mechanism, not Java `TenantContext` lifecycle or authentication. PEO RLS with real encrypted records, remaining skeleton persistence, and security integration remain pending.

```powershell
Get-Content -Raw infra/local/modulo-b/verify-aca-rls.sql | docker exec -i -e PGPASSWORD <postgres-container> psql -X -h 127.0.0.1 -U aca_app -d academic -v ON_ERROR_STOP=1
```

No Flyway clean, destructive database operation or removal of another team's resources was used. The shared outbox atomicity issue MPC-577 and PEO–IDN contract conflict remain unrelated pending work.
