# Module B local image validation (MPC-571)

> MPC-572 update: use [the current core setup](CORE-LOCAL.md) for Identity, PEO and ACA.
> Older Compose defaults and commands below are historical where they conflict with that guide.

> Historical evidence below predates merge `56721487995cc9e5c0a1563eab08e84b56e4fb1e`.
> PEO, ACA and the skeletons are now present in that merge; old image tags and
> startup diagnoses must not be treated as validation of the merged source.
> The current Compose layout is described in the profile table below. PEO and
> ACA each require an explicit image only when their Compose file is included.
>
> ACA defaults to the historical `classpath:db/migration` location. Only for a
> **new, empty** ACA database provisioned with `aca_app` and `aca_migrator`, set
> `ACA_FLYWAY_LOCATIONS=classpath:db/aca-fresh`. Do not switch an existing
> database's Flyway history to that location without an approved migration plan.

This section records the MPC-571 image-build assessment. MPC-572 adds the separate Compose configuration described below. No application code or shared Dockerfile is changed. The services are in separate, unmerged branches; a build of one isolated branch is not an integration of the branches.

## Existing image patterns and CI

Module C's [`Dockerfile`](../modulo-c/Dockerfile) is a multi-stage, parameterized local build: a Temurin 21 JDK runs Gradle Wrapper `bootJar`, and a Temurin 21 JRE Alpine runtime receives only the selected JAR. `SERVICE` selects the JAR, while `SERVICES` selects all Gradle targets built in the cached stage. The image config uses `USER 10001:10001`, `/app` and exec-form `java -jar /app/app.jar`; `JAVA_TOOL_OPTIONS` can set memory options at runtime. Actuator is supplied by the application, not the image. The Dockerfile-specific ignore file excludes common secret and build-output patterns; it is not proof that an image or its layers contain no secrets.

The Module A identity image uses an individual Dockerfile and digest-pinned JDK/JRE stages. The local C base tags are mutable: recording the digests below identifies this test's inputs, but **does not make subsequent builds bit-reproducible**. Wrapper and dependency resolution also need controlled inputs. Review approved digest pinning with the owners before claiming reproducibility. PRs #23, #24 and #27 are represented in the repository history by merges `41bb415`, `d569df4` and `d00db90`; MPC-397 was merged as `b83e92a`.

The current [image workflow](../../../.github/workflows/build-images.yml) selects `services/<service>/Dockerfile`, runs service CI, builds amd64 with Buildx and scans the resulting OCI archive. It does **not** select the Module C Dockerfile or pass its build arguments. Therefore this local reuse is not automatically CI-compatible. Service owners and CI must agree on a per-service entry point or a shared build mechanism before integration; changing the workflow or another team's Dockerfile is outside MPC-571. Avoid duplicating ten implementations before that decision. No image published here has passed the CI scanner.

## Service build inventory

For every row the Gradle target is `:services:<name>:bootJar`, and the local candidate tag is `mentorapredict/<name>:local`. Under the C pattern, its expected input is `services/<name>/build/libs/<name>.jar` and runtime path `/app/app.jar`; this naming must be validated by building each branch. Application classes are under `ec.edu.mentora.<code>` with the listed simple name. Unless overridden by `SERVER_PORT`, Spring Boot's default HTTP port is 8080. These are container ports, not reserved host ports.

| Code | Service / class | Branch source | Runtime dependencies / profile |
| --- | --- | --- | --- |
| PEO | people-service / peo.PeopleApplication | PEO | PostgreSQL and Flyway roles; Kafka relay; OIDC issuer/JWK configuration. `dev`, `qa`, `prod` profiles. |
| ACA | academic-service / aca.AcademicApplication | ACA | PostgreSQL and Flyway roles. `dev`, `qa`, `prod` profiles. |
| ADM | admissions-service / adm.AdmissionsApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| ENR | enrollment-service / enr.EnrollmentApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| SCH | schedule-service / sch.ScheduleApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| MSG | messaging-service / msg.MessagingApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| FAM | family-engagement-service / fam.FamilyEngagementApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| WEL | wellbeing-service / wel.WellbeingApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| CNV | coexistence-service / cnv.CoexistenceApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |
| DOC | official-document-service / doc.OfficialDocumentApplication | skeletons | Web and Actuator skeleton; no external service dependency configured. |

The skeletons expose `/actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness`; their common configuration includes readiness state only. PEO and ACA include the database in readiness. PEO requires `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`, `DB_MIGRATION_PASSWORD`, with optional `DB_MIGRATION_URL`, `KAFKA_BOOTSTRAP_SERVERS` and `PEO_EVENT_RELAY_DELAY_MS`. `OIDC_ISSUER_URI`, `OIDC_JWK_SET_URI` and `MENTORA_API_AUDIENCE` have common defaults but are required by the `qa` and `prod` profile configuration. ACA uses the same DB and migration variables. In `dev`, each branch provides local defaults; `localhost` inside a container points to that container, so use explicit reachable endpoints when the local dependency environment is designed. Never bake real credentials into images. Configure `SPRING_PROFILES_ACTIVE` as required by the selected deployment; the skeletons have no required profile in their common YAML.

## Isolated build procedure

Tested source heads: PEO `3c5ad0aafc4c7e4b0e3c0c0ae7e14ecb22d08ac5`, ACA `72f5fd148701ea1c2dbb19cb22b344e17fc9c1a5`, skeletons `8b7c04ef12c26918a199b7ece0fc57f41573e03e`. The Dockerfile and ignore file come from this branch at `b83e92a`. The archives use committed files only; no existing JAR is used.

From the repository root, in PowerShell, create new isolated directories and extract each commit with `git archive`. Do not reuse a directory containing user data:

```powershell
$base = Join-Path $env:TEMP 'mpc571-isolated'
New-Item -ItemType Directory -Force -Path "$base\peo", "$base\aca", "$base\skeletons" | Out-Null
git archive --format=tar --output="$base\peo.tar" 3c5ad0aafc4c7e4b0e3c0c0ae7e14ecb22d08ac5
tar -xf "$base\peo.tar" -C "$base\peo"
git archive --format=tar --output="$base\aca.tar" 72f5fd148701ea1c2dbb19cb22b344e17fc9c1a5
tar -xf "$base\aca.tar" -C "$base\aca"
git archive --format=tar --output="$base\skeletons.tar" 8b7c04ef12c26918a199b7ece0fc57f41573e03e
tar -xf "$base\skeletons.tar" -C "$base\skeletons"
docker build --progress=plain -f infra/local/modulo-c/Dockerfile --build-arg SERVICES=people-service --build-arg SERVICE=people-service -t mentorapredict/mpc571-people:local "$base\peo"
docker build --progress=plain -f infra/local/modulo-c/Dockerfile --build-arg SERVICES=academic-service --build-arg SERVICE=academic-service -t mentorapredict/mpc571-academic:local "$base\aca"
$services = 'admissions-service enrollment-service schedule-service messaging-service family-engagement-service wellbeing-service coexistence-service official-document-service'
docker build --progress=plain -f infra/local/modulo-c/Dockerfile --build-arg "SERVICES=$services" --build-arg SERVICE=admissions-service -t mentorapredict/mpc571-admissions:local "$base\skeletons"
```

For each remaining skeleton, repeat the last build with the same `SERVICES` and the desired `SERVICE` and image tag. BuildKit can reuse the common stage. The official local Dockerfile assumes those JAR paths; a failed copy is a build failure, not proof of an image. Once an image exists, verify its size, configuration and actual UID with `docker image inspect` and a short `docker run --rm --entrypoint id <image>`; run `java -version` and inspect the packaged JAR without exposing credentials. Run a service only after its real dependencies and configuration are available. Never infer non-root execution or absence of secrets solely from a Dockerfile.

## Evidence and remaining work

Docker Desktop 4.95.0, engine/client 29.8.2, Linux amd64, Compose 5.6.0 were reachable after granting access to the Docker pipe. The observed C base resolutions were JDK `sha256:928e6025be4491872ec701d072bf7a0699a91555b7a346b02b54f3729d832bea` and JRE Alpine `sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70`.

All ten images were built successfully from those archives. The first skeleton build compiled all eight `bootJar` targets; seven subsequent builds reused that common BuildKit stage. No build tests or CI image scan are implied by `bootJar`.

| Image tag used locally (`mentorapredict/…:local`) | Docker image size, bytes | Result |
| --- | ---: | --- |
| mpc571-people | 401053244 | BUILD SUCCESSFUL |
| mpc571-academic | 344571991 | BUILD SUCCESSFUL |
| mpc571-admissions | 337505451 | BUILD SUCCESSFUL |
| mpc571-enrollment-service | 337505469 | BUILD SUCCESSFUL |
| mpc571-schedule-service | 337505456 | BUILD SUCCESSFUL |
| mpc571-messaging-service | 337505468 | BUILD SUCCESSFUL |
| mpc571-family-engagement-service | 337505494 | BUILD SUCCESSFUL |
| mpc571-wellbeing-service | 337505473 | BUILD SUCCESSFUL |
| mpc571-coexistence-service | 337505493 | BUILD SUCCESSFUL |
| mpc571-official-document-service | 337505485 | BUILD SUCCESSFUL |

`docker image inspect` reported `10001:10001` and `ENTRYPOINT ["java","-jar","/app/app.jar"]` for all ten. An `id` process in each image reported `uid=10001 gid=10001`; the two priority images additionally reported Temurin Java 21.0.13.1. Their JAR manifests identify `ec.edu.mentora.peo.PeopleApplication` and `ec.edu.mentora.aca.AcademicApplication`. The eight skeleton manifests identify their corresponding classes in the table and report `Build-Jdk-Spec: 21`. The first attempt to filter the eight manifests used incorrectly quoted shell metacharacters and failed; rerunning `unzip` directly and filtering in PowerShell succeeded.

The admissions image was started with an ephemeral loopback host port and returned `UP` for health, liveness and readiness; the test container was then stopped. PEO and ACA application startup and readiness were not tested because the required database and other integration dependencies were not prepared in this subtask. The remaining skeleton application processes were not started. Inspection of ACA image history showed the expected application copy and entrypoint; this is not a complete secret scan. No complete secret scan, vulnerability scan or clean-room repeatability comparison was performed. The base runtime itself includes packages such as GnuPG; minimizing that base needs owner review.

Representative inspection and the CI selector tests:

```powershell
docker image inspect mentorapredict/mpc571-academic:local --format 'size={{.Size}} user={{.Config.User}} entrypoint={{json .Config.Entrypoint}}'
docker run --rm --entrypoint sh mentorapredict/mpc571-academic:local -c 'id; java -version; ls -l /app/app.jar; unzip -p /app/app.jar META-INF/MANIFEST.MF | head -20'
docker run --rm --entrypoint unzip mentorapredict/mpc571-admissions:local -p /app/app.jar META-INF/MANIFEST.MF
docker history --no-trunc --format '{{.CreatedBy}}' mentorapredict/mpc571-academic:local
python -m unittest discover -s .github/scripts/tests -v
```

The last command passed 42 script tests, including the missing-Dockerfile selector cases; it did not run the actual image workflow. The initial Docker calls within the restricted sandbox returned access denied to the Docker configuration and pipe; the authorized host access succeeded.

Future MPC-572/573 work must supply isolated databases, reachable broker and identity endpoints, local credentials, networking and health checks without weakening authentication. The PEO–IDN event conflict is unrelated to an individual image build and remains outside this task.

## Module B Compose (MPC-572)

[`compose.modulo-b.yml`](../../../compose.modulo-b.yml) contains the skeletons and network; add [`compose.modulo-b.peo.yml`](../../../compose.modulo-b.peo.yml) and/or [`compose.modulo-b.aca.yml`](../../../compose.modulo-b.aca.yml) for core services. These files connect to the existing external `mentora-local_default` network, configurable with `B_SHARED_NETWORK`. They cannot start or wait for the other project's dependencies. Start and verify those separately. No database, role, volume, broker or Keycloak is created here. Provision independent databases and roles; do not use the PostgreSQL administrator as an application role.

The default `postgres:5432` DNS name is the shared Compose PostgreSQL service. PEO additionally uses `kafka:29092` and Keycloak's internal JWK endpoint. **The base `compose.yml` Kafka advertises `localhost:9092`, which does not work for a container client.** The existing Module C overlay configures the internal `kafka:29092` listener; coordinate with its owner before applying that overlay or changing an already-running broker. Merely changing the bootstrap address without a correctly advertised listener is insufficient. The default issuer `http://localhost:8180/realms/mentora` must match the issuer in real tokens; the default JWK URI uses container DNS. Confirm Keycloak's reachable hostname and issuer before testing authentication. Kafka delivery, JWT authorization and cross-service communication have not been verified.

Compose profiles are independent of the Spring profile (`B_SPRING_PROFILE`, default `dev`):

| Compose profile | Selected services | Published host port |
| --- | --- | --- |
| `peo` | people-service | `127.0.0.1:${PEO_PORT:-8082}` → 8080 |
| `aca` | academic-service | none |
| `modulo-b-core` | PEO and ACA | PEO only |
| `modulo-b-skeletons` | ADM, ENR, SCH, MSG, FAM, WEL, CNV and DOC | none |

| Profile | Compose files, in order | Required image variables |
| --- | --- | --- |
| `peo` | base, PEO | `PEO_IMAGE` |
| `aca` | base, ACA | `ACA_IMAGE` |
| `modulo-b-core` | base, PEO, ACA | `PEO_IMAGE`, `ACA_IMAGE` |
| `modulo-b-skeletons` | base only | none for PEO or ACA |

The base file alone does not define PEO or ACA: `config --services` for one of
their profiles with only the base file returns an empty list. Always include
the corresponding file and check the selected service list before starting.
Compose interpolates every included file, so including both core files requires
both image variables even if only one of their profiles is selected. Skeleton
image defaults are historical mutable tags; choose and verify suitable images
with the corresponding `*_IMAGE` variables before starting them.

All applications listen on their image's internal port 8080. Only PEO is published by this configuration; other services are reachable on the shared Docker network, not publicly exposed on the host. Port 8082 was free in the local check and does not match the defaults in the inspected A/C Compose files, but another process can claim it later; set `PEO_PORT` as needed. The readiness health check uses BusyBox `wget` and `grep`, verified in the MPC-571 runtime images. A healthy skeleton is not proof of business functionality. PEO/ACA readiness includes their database.

`PEO_DB_NAME`, `PEO_DB_USER`, `PEO_DB_PASSWORD`, `PEO_DB_MIGRATION_USER` and `PEO_DB_MIGRATION_PASSWORD` configure PEO; corresponding `ACA_` variables configure ACA. Defaults use different database and role names but empty passwords; these names do not create roles or grant rights. Supply local credentials privately through the environment, not source control. `B_KAFKA_BOOTSTRAP_SERVERS`, `B_OIDC_ISSUER_URI`, `B_OIDC_JWK_SET_URI`, `B_OIDC_AUDIENCE` and `B_JAVA_TOOL_OPTIONS` configure PEO integration or JVM operation. PEO and ACA require explicitly selected image tags; verify their provenance before use.

After the prerequisites and verified images exist, from the repository root:

```powershell
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml --profile peo up -d --pull never
docker compose -f compose.modulo-b.yml -f compose.modulo-b.aca.yml --profile aca up -d --pull never
# Alternatively, select both without starting the skeletons:
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.aca.yml --profile modulo-b-core up -d --pull never
docker compose -f compose.modulo-b.yml --profile modulo-b-skeletons up -d --pull never
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.aca.yml --profile modulo-b-core --profile modulo-b-skeletons ps -a
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml --profile peo logs --tail 100 people-service
Invoke-RestMethod http://127.0.0.1:8082/actuator/health/readiness
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.aca.yml --profile modulo-b-core --profile modulo-b-skeletons stop
```

If `PEO_PORT` is overridden, use its value in the URL. Select one internal service explicitly for diagnosis with `docker compose ... exec <service> wget -qO- http://127.0.0.1:8080/actuator/health`; use `/liveness` or `/readiness` below `/actuator/health`. Stopping this project does not remove volumes. Do not run the commands above expecting PEO/ACA readiness before databases, separate roles and credentials exist.

### MPC-572 execution evidence

The commands in this historical section describe the former single-file layout;
use the current multi-file commands above for new runs.

On the inspected machine Docker Engine 29.8.2 and Compose 5.6.0 were available; `docker ps` initially listed no running containers. The network `mentora-local_default` was absent. The Compose config resolved successfully and a JSON assertion confirmed ten services, only one loopback host port, one external network and no volumes. Profile resolution selected exactly PEO, ACA, both, or the eight skeletons respectively.

The MPC-571 images were reused: source commits PEO `3c5ad0aafc4c7e4b0e3c0c0ae7e14ecb22d08ac5`, ACA `72f5fd148701ea1c2dbb19cb22b344e17fc9c1a5`, skeletons `8b7c04ef12c26918a199b7ece0fc57f41573e03e`; PEO and ACA local image IDs were `sha256:d52ad97e1fc40e8efbd81975242d767f1745906a009f2628dbcef41a975fc1a2` and `sha256:59f8a0f5f716c6a84ed9c9c7dd0022580a0db6b0a5fa253eea34ecf6241ed933`. Images and source branches have not been integrated into dev.

For the actual tests, an isolated `mpc572-validation` network and Compose project were used, with `B_JAVA_TOOL_OPTIONS=-Xmx128m`. All eight skeleton containers became healthy and each returned `UP` from health, liveness and readiness. PEO and ACA were selected and started individually, then each exited 1 when Flyway could not resolve `postgres` on the intentionally isolated network (`UnknownHostException: postgres`). This proves selection and exposes the missing dependency, not a database connectivity, security or integration success. All test containers were stopped; the stopped containers and test network remain. No volume was removed. MPC-573 must provision and verify the independent databases/roles; authentication and inter-service integration remain pending their owners' work, including MPC-557 where applicable.

The test sequence used the following commands, with no PostgreSQL or other service attached to that network:

```powershell
docker network create mpc572-validation
$env:B_SHARED_NETWORK = 'mpc572-validation'
$env:B_JAVA_TOOL_OPTIONS = '-Xmx128m'
docker compose -p mpc572-validation -f compose.modulo-b.yml --profile modulo-b-skeletons up -d --pull never --no-deps
docker compose -p mpc572-validation -f compose.modulo-b.yml --profile peo up -d --pull never --no-deps people-service
docker compose -p mpc572-validation -f compose.modulo-b.yml --profile aca up -d --pull never --no-deps academic-service
docker ps -a --filter label=com.docker.compose.project=mpc572-validation
docker logs mpc572-validation-people-service-1
docker logs mpc572-validation-academic-service-1
docker exec mpc572-validation-admissions-service-1 wget -qO- http://127.0.0.1:8080/actuator/health/readiness
docker compose -p mpc572-validation -f compose.modulo-b.yml --profile peo --profile aca --profile modulo-b-skeletons stop
```

The `docker exec` check was repeated for all eight skeletons and all three health paths. Choose a fresh project and network name for another isolated run, and ensure the chosen host port is free. The `docker network create` command fails if the test network already exists; it does not replace it.
