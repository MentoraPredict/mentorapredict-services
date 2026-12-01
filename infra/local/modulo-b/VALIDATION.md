# Module B local environment validation (MPC-574)

Status: **PARTIALLY VALIDATED; not ready for integration**. The three service branches remain separate. This report does not assert that their combination exists in `dev`, that the business workflows work, or that Kafka, gRPC or JWT integration has passed.

## Sources and environment

Validated image sources, from the isolated MPC-571 archives: PEO `3c5ad0aafc4c7e4b0e3c0c0ae7e14ecb22d08ac5`, ACA `72f5fd148701ea1c2dbb19cb22b344e17fc9c1a5`, eight skeletons `8b7c04ef12c26918a199b7ece0fc57f41573e03e`. Local PEO includes three commits after the local remote-tracking ref `4c7057e`; no newer commit than the tested local PEO or ACA heads was found locally. This is not a network refresh. The MPC-571 image IDs remain the same: PEO `sha256:d52ad97e1fc40e8efbd81975242d767f1745906a009f2628dbcef41a975fc1a2`, ACA `sha256:59f8a0f5f716c6a84ed9c9c7dd0022580a0db6b0a5fa253eea34ecf6241ed933`; the eight IDs were also inspected in this run. Source provenance relies on the prior recorded isolated builds, not on a source label embedded in these images. Image tags are mutable.

Docker Desktop 4.95.0, Engine 29.8.2, Compose 5.6.0, Linux amd64/WSL2; host Java 21.0.12.1; wrapper Gradle 9.2.1. PostgreSQL **17.12** was tested in a new isolated container. Shared Compose specifies `postgres:17-alpine`, but no shared PostgreSQL instance was running, so its runtime version is **NOT VERIFIED**. Docker image configuration for all ten showed `10001:10001` and exec-form `java -jar /app/app.jar`; effective UID, Java 21 and JAR manifests were checked in MPC-571. This run used `JAVA_TOOL_OPTIONS=-Xmx128m` for containers. No complete image secret or vulnerability scan was run, and mutable base tags prevent claiming bit-reproducible builds or automatic CI compatibility.

`grant-aca-app.sql` is tracked in commit `f9b7010`, not untracked. Its presence is not evidence of ACA owner approval: it is a diagnostic/narrow post-migration grant, never executed on the shared cluster in this task. The approved procedure remains blocked until ACA resolves the migration grant and agrees its permissions.

## Service matrix

All images were built in MPC-571, with non-root execution and Java 21 checked then; this run rechecked image metadata, not a fresh rebuild. Compose config passed for all ten. A database marked provisioned below is a database in the isolated PostgreSQL, not in the shared environment. `UP` under H/L/R means health, liveness and readiness, respectively.

| Code / service | Image / non-root | Database / migrations | This run: startup and H/L/R | Functional tests / final state |
| --- | --- | --- | --- | --- |
| PEO people-service | PASSED (MPC-571), config rechecked | PASSED isolated / V1–V3 PASSED | FAILED / BLOCKED | Unit PASSED, integration FAILED; bean missing |
| ACA academic-service | PASSED (MPC-571), config rechecked | PASSED isolated / V1 FAILED | FAILED / BLOCKED | Unit and integration PASSED with `svc_app` test fixture; configuration BLOCKED |
| ADM admissions-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| ENR enrollment-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| SCH schedule-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| MSG messaging-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| FAM family-engagement-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| WEL wellbeing-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| CNV coexistence-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |
| DOC official-document-service | PASSED (MPC-571), config rechecked | PASSED isolated / NOT APPLICABLE | PASSED / UP/UP/UP | NOT EXECUTED; PARTIALLY VALIDATED: skeleton |

`docker compose config --quiet` passed; the `peo`, `aca`, `modulo-b-core` and `modulo-b-skeletons` profiles selected 1, 1, 2 and 8 expected services. Only PEO publishes a host port, `127.0.0.1:8082` by default; the others use internal 8080 only. The Compose network is external and no B volumes are declared. Kafka's base listener advertises localhost; see [local guide](README.md) before connecting it from a container. Health probes run BusyBox wget inside the validated runtime images.

## New executions and prior evidence

In a new isolated PostgreSQL container, provisioning ran twice successfully. Queries found ten databases and twenty roles without superuser, create-role, create-database or bypass-RLS flags. PEO app → ACA DB and ACA app → PEO DB both failed CONNECT; PEO app's attempt to create a table failed `42501`. PEO Flyway applied V1–V3, then its service exited 1. ACA V1 failed with `ERROR: role "svc_app" does not exist`, and exited 1. No `svc_app` was created for this run. The eight skeletons were started through Compose in project `mpc574-validation`: each eventually returned UP on health, liveness and readiness and logged startup. An initial admissions probe was early and returned connection refused; the later complete retry passed. No business requests were asserted.

MPC-573's separate isolated diagnostic created a NOLOGIN `svc_app` fixture, applied ACA V1–V2, ran the narrow ACA grant, inserted and reran synthetic seeds, and verified RLS using `aca_app`: wrong-tenant insert `42501`, cross-tenant reference `23503`, visibility and update isolation. Those are **prior, conditional** results, not an approved shared deployment. See [DATABASE.md](DATABASE.md). `app.tenant_id` can be set by a holder of application database credentials; RLS does not itself authenticate institutional identity. Java request-to-transaction context and JWT isolation require MPC-575 and security review.

Gradle Wrapper was executed this run in the isolated source copies with `test` and `integrationTest`, two workers and Testcontainers. PEO: `test` 32 passed, including its `ArquitecturaHexagonalTest`; `integrationTest` 9 failed, all during context initialization with missing `TenantContextFilter`. ACA: `test` 32 passed, including `ArquitecturaHexagonalTest` and component health tests; `integrationTest` 7 passed, none skipped. ACA's test fixture uses `svc_app`; this success does not validate the independent `aca_app` Compose design. These results are not end-to-end integration across modules. The initial wrapper `--version` in the sandbox failed because `C:\.gradle` was unwritable; setting `GRADLE_USER_HOME` to the actual user Gradle directory in the isolated test process worked. No global cache was deleted.

## Diagnoses and decisions

| Priority / issue | Evidence and impact | Owner / resolution criterion |
| --- | --- | --- |
| High: PEO startup | `PeopleApplication` scans its package; `SeguridadPeoConfig.peopleSecurity` requires `TenantContextFilter`; the filter has neither component annotation nor a main-source bean definition. Exact exception: `No qualifying bean of type 'ec.edu.mentora.peo.interfaces.TenantContextFilter' available`. | PEO, MPC-484/495/497 and MPC-575: register exactly one filter in the security chain, avoid duplicate servlet registration, keep ordering after bearer authentication, and test authenticated tenant setup and `finally` cleanup; rerun startup and 9 integration tests. No circular dependency is evidenced. |
| High: ACA grant | V1 grants `svc_app`, not `aca_app`; isolated fresh Compose fails before startup. | ACA, MPC-485: agree independent app role and least-privilege grants; account for existing Flyway checksums and use an additive migration where V1 has already been applied, with a reviewed bootstrap strategy for fresh databases. Test both new and already-migrated databases; do not edit applied migration in this branch. |
| High: PEO seeds | Encrypted column requires approved encryption; no approved generator established. | PEO/security, MPC-576: implement reviewed encryption and synthetic-data flow; never use plaintext or arbitrary bytes as ciphertext. |
| High: PEO–IDN events | Payload, envelope, revision and key differ between independently developed branches. | A/B owners, MPC-555: agree contract and verify producer/consumer before integration. |
| High: SQL tenant context / JWT | Database role can set the tenant variable; health doesn't validate JWT or tenant provenance. | Security/PEO, MPC-575 and MPC-557: authenticated tenant propagation and negative end-to-end tests. |
| High: outbox | Shared JDBC connection atomicity unverified. | Platform, MPC-577: prove shared transaction, rollback and duplicate handling. |
| Medium: quality | Previously observed global Spotless failure in sample-service; not rerun in MPC-574. | Sample owner: fix separately; rerun global check without disabling it. |
| High: integration / CI | PEO, ACA, skeletons and contracts remain separate; image CI selects per-service Dockerfiles rather than the C local Dockerfile. | Owners of MPC-484/485/554/555 and CI: reconcile branches and image build selection; rerun required checks. |

## Reproducible commands

Prerequisites: Windows PowerShell, Docker Desktop with WSL2 Linux containers, JDK 21 and access to the network/dependencies. Build verified source archives and images following [MPC-571 commands](README.md#isolated-build-procedure); provide 20 private password variables and review [database prerequisites](DATABASE.md) before any authorized provisioning. Do not use the conditional ACA fixture on shared infrastructure. Without approved ACA migration and PEO fix, the following Compose commands cannot yield a fully healthy core:

```powershell
docker version
docker info
docker compose version
docker ps -a
docker image ls
docker network ls
docker volume ls
docker compose -f compose.modulo-b.yml --profile modulo-b-core config --quiet
docker compose -f compose.modulo-b.yml --profile peo config --services
docker compose -f compose.modulo-b.yml --profile aca config --services
docker compose -f compose.modulo-b.yml --profile modulo-b-skeletons config --services
docker compose -f compose.modulo-b.yml --profile peo up -d --pull never
docker compose -f compose.modulo-b.yml --profile aca up -d --pull never
docker compose -f compose.modulo-b.yml --profile modulo-b-core ps -a
docker compose -f compose.modulo-b.yml --profile modulo-b-core logs --tail 100
Invoke-RestMethod http://127.0.0.1:8082/actuator/health/readiness
docker compose -f compose.modulo-b.yml --profile modulo-b-core stop
```

Use `--profile modulo-b-skeletons` to start or stop the eight skeletons; use `docker compose ... exec <service> wget -qO- http://127.0.0.1:8080/actuator/health/readiness` for an internal service. Substitute a configured `PEO_PORT` when needed. Do not run commands against another team's resources. For isolated source archives from the prior guide:

```powershell
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
Push-Location "$env:TEMP\mpc571-isolated\peo"
.\gradlew.bat :services:people-service:test :services:people-service:integrationTest --no-daemon --max-workers=2
Pop-Location
Push-Location "$env:TEMP\mpc571-isolated\aca"
.\gradlew.bat :services:academic-service:test :services:academic-service:integrationTest --no-daemon --max-workers=2
Pop-Location
```

The PEO command currently fails as documented. Reports live under each isolated copy's `services/<service>/build/reports/tests/`. For PostgreSQL provisioning, SQL seed and RLS commands, including their restrictions, use [DATABASE.md](DATABASE.md). The MPC-574 test containers were stopped; their existing network and volumes were not removed.

## MPC-556 status and review draft

- MPC-571: images built and non-root checked; CI integration, image scanning and immutable base policy remain pending.
- MPC-572: Compose syntax and skeleton health validated; core startup is blocked.
- MPC-573: isolated databases, roles, conditional ACA seed and SQL isolation checked; ACA role reconciliation and PEO encryption remain blocked.
- MPC-574: diagnostics and validation performed; PEO integration tests failed and cross-module integration remains unverified. Do not close MPC-556 as fully complete.

### Proposed PR: `feat(infra): configure Module B local environment`

**Source / destination:** `feat/MPC-556-infra-local-module-b-environment` → `dev`.

**Summary:** Prepare and assess local Module B images, Compose and isolated database provisioning. Document the remaining cross-branch and service startup blockers.

**Jira task:** Refs: MPC-556.

**Module:** B. **Type of change:** infrastructure, tests and documentation.

**Commits Included:**

| Commit | Title | Author | Jira |
| --- | --- | --- | --- |
| `b6ecac8` | docs(docker): document Module B image validation | Soldier | MPC-571 |
| `6bc58a9` | feat(docker): configure Module B local compose environment | Soldier | MPC-572 |
| `f9b7010` | feat(database): provision Module B databases and seed data | Soldier | MPC-573 |

Add the MPC-574 commit after it is created; do not invent its hash.

**Changes:** Add the B Compose configuration, independent local database/role provisioning, optional synthetic ACA seeds, validation and operations documentation.

**Impact:** Local development configuration and database provisioning only. Images come from unmerged service branches; infrastructure scripts require review before operating on a shared database.

**How it was tested:** Compose config and eight skeleton health checks passed; isolated PostgreSQL provisioning, PEO migration and role-denial checks passed. ACA unit/component and integration tests passed with their existing shared-role fixture. PEO unit/component tests passed but all nine integration tests failed due to the missing filter; ACA startup against the independent-role design failed. Full secret scanning and cross-module end-to-end tests were not executed.

**Rollback plan:** Revert the merge commit if merged; stop only B containers. Provisioned databases and data are not deleted automatically and require a separately reviewed data-retention plan.

**Notes for the reviewer:** Do not merge until required checks and owners agree PEO MPC-484, ACA MPC-485, skeletons MPC-554, contracts MPC-555 and security MPC-557 dependencies. Review the ACA `svc_app` migration grant, PEO filter bean, encryption MPC-576 and outbox MPC-577. The conditional ACA grant is not approval for shared infrastructure.
