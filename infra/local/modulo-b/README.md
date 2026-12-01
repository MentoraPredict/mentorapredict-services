# Module B local image validation (MPC-571)

This is an image-build assessment, not a Compose environment. No application code or shared Dockerfile is changed. The services are in separate, unmerged branches; a build of one isolated branch is not an integration of the branches.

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
