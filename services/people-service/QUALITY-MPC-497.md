# People service quality assessment (MPC-497)

## Profile registration continuation

On base commit `9b25131`, the three `RegistrarPerfil*Service` classes were refactored from fan-out **9 to 7** each, without changing the Checkstyle limit of 7 or adding suppressions. `ConsultarPersonasUseCase` now provides the existing person lookup and missing-person behavior. The new `RegistroPerfiles` application component owns the cohesive operation of persisting a specific institutional profile and recording its corresponding event, in that order, inside the calling use case's existing transaction. Each input use case still selects and creates its own domain profile. The component is not a general dependency container.

The isolated final `checkstyleMain` run reports **8 errors**, down from 11; none are in the three profile services or the new component. Thus the profile-group objective passes, while the overall task still fails because of eight other classes outside this intervention. For an exact metric, a separate temporary Checkstyle diagnostic configuration with the same package exclusions and `max=0` reported 7 for each profile service; that expected diagnostic failure did not change the project's rules.

`spotlessCheck` passed. `test` recorded **42 passed, 0 failed, 0 skipped**; `integrationTest` recorded **11 passed, 0 failed, 0 skipped**. The extra four unit cases check all profile kinds, person-not-found behavior, event order and persistence failure. The extra PostgreSQL integration case verifies rollback of both the student profile and its event. The 38 previous unit/component cases and 10 prior integration cases remain. ArchUnit is included in `test`. Gradle was run from an isolated archive using:

```powershell
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
.\gradlew.bat :services:people-service:checkstyleMain :services:people-service:spotlessCheck :services:people-service:test :services:people-service:integrationTest --continue --no-daemon --max-workers=2
```

The combined command exits nonzero solely because `checkstyleMain` still reports the eight unrelated findings. An initial new integration test failed NullAway compilation; the nullable query result was corrected before the final successful test run. No SpotBugs or image build was run in this profile-only intervention. The older tables below are historical.

## Production Checkstyle continuation

Starting from `6b55891`, the 12 main-source violations were reproduced using `checkstyleMain`. Cohesive changes introduced domain registration factories, separated authenticated JWT tenant resolution from the servlet filter and separated paginated queries from individual lookup while retaining the caller's transaction. The result is **11 remaining violations**; `TenantContextFilter` no longer appears. `RegistrarPersonaService` fell from 10 to 9 and `PersonaQueriesJdbcAdapter` from 9 to 8; the profile services remain at 9. The other eight original findings are unchanged. No checkstyle rule or suppression was changed. This is an incomplete result, not a successful `checkstyleMain`.

The tests were run in the isolated copy after these changes: 38 `test` and 10 `integrationTest` cases passed, none skipped. A combined invocation failed `spotlessCheck` on formatting of the two new helpers; those exact formatting differences were subsequently corrected in the working tree but `spotlessCheck` was not rerun. Kafka emitted connection warnings during integration-test shutdown. No full build, SpotBugs, Docker or unrelated service changes were attempted in this continuation. Further cohesive work on the 11 classes remains necessary; no claim is made that these remaining refactors are impossible.

## Continuation: local results

The follow-up on base commit `742cb57` remains **incomplete**: the service build still fails. Two cohesive refactors remove two of the 18 previously reported Checkstyle findings. JWT claim validation and JWT decoder configuration now have separate responsibilities from servlet filter and security-chain registration; `SeguridadPeoConfig` no longer appears in the main report. Creation and update tests were separated by behavior; `CasosDeUsoPersonasTest` no longer appears in the test report and the original checks, including the encrypted bytes and active state, remain. The new classes do not add Checkstyle findings. The current totals are **12 main, 1 test and 3 integration**, all still `ClassFanOutComplexity` > 7. The previous table below remains historical; its remaining entries still apply except those two resolved entries.

The Jackson 3 `ObjectWriter` is created from the injected, configured `ObjectMapper` and is reusable with immutable serialization configuration. The existing Outbox contract and rollback integration tests passed with this writer. This removes the EI2 report for the stored `ObjectMapper` reference. The three other `EI_EXPOSE_REP2` reports remain on the two Spring-managed `JdbcTemplate` references and the `KafkaTemplate` reference. Their intentional sharing must preserve transactions and producer lifecycle. No project precedent or policy was found authorizing a narrowly scoped exception; review of the exact treatment is pending. No suppression or global configuration change was added.

Actual validation in the isolated copy: `spotlessApply`, the three Checkstyle tasks, the three SpotBugs tasks, `test`, `integrationTest` and `build` with `--continue`. Result: **BUILD FAILED** on all three Checkstyle tasks and `spotbugsMain`. `spotbugsTest`, `spotbugsIntegrationTest` and `spotlessCheck` passed. `test`: 38 passed, 0 failed, 0 skipped; `integrationTest`: 10 passed, 0 failed, 0 skipped. Compilers including Error Prone and NullAway completed. JaCoCo reported 53/57 domain lines (92.98%); the documented CI threshold is 80%. H1–H10 are exercised through the existing ArchUnit test. The new JAR task completed, but the requested new Docker image and health validation were conditional on a successful build and were **not executed**. No claim is made about real Keycloak or IDN integration or MPC-577.

The 16 outstanding Checkstyle findings and three EI2 findings are not resolved by this change. They require further cohesive refactoring and a reviewed treatment of shared framework collaborators; the build should not be merged as green. The remaining sections preserve the earlier evidence for comparison.

Status: **build blocked**. Validation used a clean `git archive` of `06dc6e1` with the two test fixture changes applied, in an isolated directory. It did not disable any check. The earlier commit `3c5ad0a` was separately checked to distinguish existing violations from changes introduced by `06dc6e1`. The refactor extracts synthetic JWT construction and cleanup from `TenantContextFilterTest` into `TenantFilterJwt`; the four test cases and their assertions remain in place. The filter, security configuration, JDBC, migrations and Outbox implementation are unchanged.

## Checkstyle

`ClassFanOutComplexity` limit is **7**, per `config/checkstyle/checkstyle.xml`; the reported values below are coupling metrics, not proof that a dependency is unnecessary. For each row the proposed next step is to examine the stated responsibility and extract cohesive collaborators or shared fixtures only where they reduce real coupling; do not hide dependencies or alter rules. Values are `3c5ad0a` → `06dc6e1` → current. Line numbers are from the current report.

| Class / line | Before → filter fix → current | Cause / candidate review |
| --- | --- | --- |
| `ActualizarPersonaService:12` | 10 → 10 → 10 | Commands, queries, encrypted data and events in an atomic operation; review cohesive update orchestration. |
| `AsociarRepresentanteService:12` | 10 → 10 → 10 | Relationship rules and ports; review validation boundaries. |
| `ConsultarPersonasService:8` | 8 → 8 → 8 | Query DTOs, port and missing-person error; review query error boundary. |
| `PerfilesService:10` | 8 → 8 → 8 | Aggregates three profile use cases and queries; review profile orchestration. |
| `PersonasService:9` | 9 → 9 → 9 | Aggregates create, query, update and list ports; review interface boundaries. |
| `RegistrarPerfilDocenteService:13` | 9 → 9 → 9 | Profile validation, port and events; review cohesive collaborator. |
| `RegistrarPerfilEstudianteService:13` | 9 → 9 → 9 | Profile validation, port and events; review cohesive collaborator. |
| `RegistrarPerfilRepresentanteService:13` | 9 → 9 → 9 | Profile validation, port and events; review cohesive collaborator. |
| `RegistrarPersonaService:14` | 10 → 10 → 10 | Domain creation, identifiers, port and events; preserve same transaction. |
| `PersonaQueriesJdbcAdapter:15` | 9 → 9 → 9 | Query mapping, filter and paging types; review SQL/paging composition. |
| `PersonasController:14` | 9 → 9 → 9 | REST models, mapping and application port; review DTO mapping boundary. |
| `SeguridadPeoConfig:27` | 14 → 15 → 15 | JWT decoder, security chain and filter registration; consider separating cohesive configuration responsibilities without changing ordering or bean registration. |
| `TenantContextFilter:16` | 10 → 10 → 10 | Servlet, authentication, claim parsing and context; review claim validation as a cohesive unit. |
| `CasosDeUsoPersonasTest:22` | 11 → 11 → 11 | Multiple application/domain collaborators; review behavior-based test fixtures. |
| `PersonasApiTest:27` | 11 → 11 → 11 | MVC, security and mocked use cases; review focused fixtures. |
| `TenantContextFilterTest:14` | absent → 10 → **passes** | Synthetic JWT setup moved to fixture; no assertions removed. |
| `AislamientoRlsIT:27` | 17 → 17 → 17 | Multiple real repositories and transactions; review behavior-based integration fixtures. |
| `OutboxEventosIT:23` | 13 → 13 → 13 | DB, Kafka and transaction assertions; preserve rollback coverage if splitting fixtures. |
| `PersonasApiIT:28` | 8 → 13 → 13 | API and filter registration tests; consider distinct security-chain integration fixture. |

At `3c5ad0a`, `PersonasApiIT` additionally failed `VisibilityModifier` for `mvc`; that was fixed in `06dc6e1`. The checkstyle totals at `06dc6e1` were 13 main, 3 test and 3 integration; now they are 13, 2 and 3. None of the remaining violations has been declared resolved.

## SpotBugs

All four `EI_EXPOSE_REP2` (`EI2`) remain, with no suppressions added:

| Constructor / line | Stored reference | Assessment and proposed treatment |
| --- | --- | --- |
| `TenantJdbc:20` | `JdbcTemplate` | Injected Spring JDBC collaborator is intentionally shared but mutable configuration exists; evaluate a precise project-approved treatment, preserving transaction-bound DataSource behavior. |
| `OutboxEventoPeoAdapter:16` | `JdbcTemplate` | Same transaction-sensitive shared collaborator; copying or replacing it without transaction proof is inappropriate. |
| `OutboxEventoPeoAdapter:17` | `ObjectMapper` | Injected serialization collaborator shared with application configuration; assess mutability/lifecycle and narrowly document any accepted exception. |
| `RelayKafkaPeo:23` | `KafkaTemplate` | Managed producer collaborator; preserve producer configuration and lifecycle. |

These are possible false positives for intentional dependency injection, not a proof that mutations are impossible. The repository's existing `config/spotbugs/generated-exclude.xml` only excludes generated REST code; it is not a general policy approving these exceptions. No broad exception, threshold change or defensive copy was introduced. Agree a narrowly justified project treatment and test it, including `OutboxEventosIT` rollback, before claiming SpotBugs success. MPC-577 concerns the separate shared Outbox atomicity issue.

## Executed validation

Run against the isolated copy with Java 21 and Gradle Wrapper, Docker available for Testcontainers:

```powershell
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
.\gradlew.bat :services:people-service:checkstyleMain :services:people-service:checkstyleTest :services:people-service:checkstyleIntegrationTest :services:people-service:spotbugsMain :services:people-service:spotbugsTest :services:people-service:spotbugsIntegrationTest :services:people-service:spotlessCheck :services:people-service:test :services:people-service:integrationTest :services:people-service:build --continue --rerun-tasks --no-daemon --max-workers=2
```

Actual result: **BUILD FAILED** on the three Checkstyle tasks and `spotbugsMain`. `spotbugsTest`, `spotbugsIntegrationTest` and `spotlessCheck` passed. Compilation with Error Prone and NullAway succeeded. The rerun executed 38 `test` and 10 `integrationTest` cases with zero failures or skips; ArchUnit is included in `test`. JaCoCo's test report records 53 covered and 4 missed domain lines (92.98%); this exceeds the 80% domain-line threshold described by the repository CI, but the CI workflow itself was not executed. The report reflects the Gradle test report, not end-to-end coverage.

Per the requested sequence, no new Docker image or health run was performed because the service build did not pass. Earlier Docker success belongs to the prior functional correction, not this quality run. Keycloak/IDN integration and shared Outbox atomicity remain unverified. Do not merge on the basis of this partial result.
