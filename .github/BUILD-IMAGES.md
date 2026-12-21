# Service image builds

PEO and ACA include the public AWS RDS global root bundle at `/app/rds-ca.pem`, readable by
UID 10001. The smoke test compares the image file with the repository bundle. The source is
the [AWS RDS certificate bundle](https://truststore.pki.rds.amazonaws.com/global/global-bundle.pem)
(SHA-256 `90a6f1a7978a1b1b096dca6c57511ca48d3b8cf052f8e704baf358f34ea2f21b`).
Review and update the bundle when AWS rotates its roots. Composition 84 must set
`database_ca_path` to `/app/rds-ca.pem` and use the actual RDS writer hostname; this preserves
`sslmode=verify-full` for runtime and Flyway. The smoke uses local PostgreSQL and does not prove
an RDS TLS connection. Both `people-service` and `academic-service` require pre-existing,
immutable ECR repositories of those names in each enabled laboratory; composition 84 receives
their published digest URIs under `PEO` and `ACA`. Provisioning and rollout are separate work.

PEO and ACA use the existing image smoke-test entry point with unique, isolated
GitHub Actions projects and an ephemeral PostgreSQL instance. The smoke reuses
the Module B Compose definitions and database provisioning SQL; ACA receives a
small synthetic fixture. Only the randomly named projects and their own volumes
are removed. This checks migrations and HTTP readiness for the selected image;
it does not activate the candidate facade, validate JWT or prove PEO–ACA TLS.
The Module B smoke refuses to run outside a GitHub Actions CI environment.

`cd.yml`, the workflow `CD`, builds on every push to `qa` each service that has a
Dockerfile, and Keycloak from `infra/keycloak`, **unless every active laboratory
already has an image of that code**: a merge deploys the whole environment (see
[continuous delivery](DEPLOY.md)), but only the missing images are built. Before
building, one job per laboratory asks its ECR, read only, which services have an
image tagged `sha-<commit>` whose commit has the same sources as the merged one
(`IMAGE_SOURCES` in `environment_layers.py`, the same rule the deployment uses to
choose what to run). The images missing in at least one laboratory are built,
scanned and published to all of them; the others are reused. A laboratory that is
off or whose session ended does not answer and does not count. If none answers,
or if ECR cannot be asked, everything is built, as before; a manual run builds
what it was asked for. When nothing is missing, the build and the publication are
skipped and the deployment goes on. It does not repeat the tests:
the CI of the pull request runs them, and the rule of `qa` requires the branch to
be up to date, so the merged code is the tested code. Manual and reusable
invocations accept a service directory such as `identity-service` or
`ALL-SERVICES`.

Pull requests targeting `dev` run static analysis and the repository secret scan;
tests are off unless enabled by repository variables (see the README). Pull
requests targeting `qa` or `main`, manual CI runs, and reusable CI calls run
static analysis, unit tests and functional tests of the selected services. A
shared change selects `ALL-SERVICES`; otherwise, only affected service
directories are selected.

Pull requests can also build and start images before the merge, without
publishing them. Towards `dev` this is off unless the repository variable
`CI_IMAGENES_EN_DEV` is `true`, and then it happens only when a Dockerfile or a
build file changes. Towards `qa` it always runs, and also covers every image that
`cd.yml` will build after the merge. Pull requests targeting `main`
build no image.

To run checks manually, open **Actions > CI > Run workflow**, select the branch,
and enter a service name or `ALL-SERVICES`. To build and scan an image manually,
use **Actions > CD > Run workflow** with the same selection.
Publication is attempted only when the selected branch is `qa`, and such a run also
creates or updates QA in the selected laboratories that allow it.

Another workflow in this repository can call the reusable CI job:

```yaml
jobs:
  validate:
    uses: ./.github/workflows/ci.yml
    with:
      servicio: identity-service
```

Use `ALL-SERVICES` to check every supported service.
The image workflow can also be called as a reusable job with
`uses: ./.github/workflows/cd.yml` and the same `servicio` input. Its caller must grant
`contents: write`, which the job that tags a version asks for.

Each service owns `services/<service>/Dockerfile`. The build context is the
repository root, so the Dockerfile and its `Dockerfile.dockerignore` should
reflect the files it needs. `compose.yml` remains the local orchestration
configuration; the workflow does not use it to build images.

`identity-service` downloads Gradle and its dependencies in a separate layer,
before copying the sources. That layer is reused until a Gradle build file,
`gradle/`, `build-logic/` or a base image changes. The `build-files` stage and
the `downloadDependencies` task (from `mentora.servicio`) make this possible;
use the same pattern in other service Dockerfiles. Every Gradle step of the
workflows and of the images goes through `gradle/retry-gradle.sh`: it retries
the `429 Too Many Requests` of Maven Central, which several builds provoke at
the same time, and returns any other failure at once. The images also lower the
parallel downloads. In GitHub Actions the layers
are stored in the Actions cache, one scope per service. The first build, or one
after a cache eviction, still downloads everything. Base images are pinned by
digest, so their updates must be made explicitly.

The workflow reports selected services without a Dockerfile in the summary
and as a warning, but their absence does not fail the workflow. Services that
do have a Dockerfile are built in parallel, and publication waits for the
entire build and scan job to succeed. Images are built for `linux/amd64`
(ECS `X86_64`); each image that passes the security scan is
uploaded as an OCI archive named `image-<service>-<commit SHA>`, retained for
seven days. On an authorized push or manual run on `qa`, separate jobs download
this archive and its scan identity, check both, and publish to the existing
ECR repository named after the service in each active laboratory. It requires immutable tags and uses
`sha-<7 characters>`; an existing tag is accepted only if it already points
to the same digest. The copy must preserve the scanned build's digest, which
is then checked in ECR. Image signing is tracked separately in MPC-180; a
published image is not automatically signed.

### QA publication configuration

There is one QA per laboratory, A, B and C, each one with the services of every
module. Whoever wants the images turns their laboratory on: nobody waits for
another person's session, and nothing is sent to a laboratory whose owner did
not ask for it. Configure the GitHub environments `MOD-A-QA`,
`MOD-B-QA` and `MOD-C-QA`, each limited to the `qa` branch, with the same names:

| Name | Kind | Value |
| --- | --- | --- |
| `AWS_ACCESS_KEY_ID` | Secret | From the credentials of the lab session |
| `AWS_SECRET_ACCESS_KEY` | Secret | From the credentials of the lab session |
| `AWS_SESSION_TOKEN` | Secret | From the credentials of the lab session |
| `AWS_ACCOUNT_ID` | Secret | The 12 digits of the account; a secret so that logs hide it |
| `AWS_REGION` | Variable | `us-east-1` or `us-west-2` |
| `PERMITIR_DESPLIEGUE_AWS` | Variable | `true` to let the workflows change the account; any other value, or none, to leave it untouched |

`PERMITIR_DESPLIEGUE_AWS` is the permission of each owner over their account,
for every workflow that changes it. It is read when the job starts, so change it
before the merge. The workflows that publish or deploy read it, and change nothing
unless it is `true`.

The publication tries the three laboratories for every image:

| State of a laboratory | Result |
| --- | --- |
| Switched off (`PERMITIR_DESPLIEGUE_AWS` is not `true`) | Skipped with a warning |
| No credentials, expired credentials or session ended | Skipped with a warning |
| ECR answers `AccessDenied` | Skipped with a warning that names both causes: the session ended or the role lacks ECR permissions. If the laboratory is on, check the role |
| Switched on and active | The image is published |
| Switched on and active, but the publication fails (wrong account, missing or mutable repository, another image under the tag) | That job fails |
| No laboratory received an image | The run fails |

Each laboratory that receives images needs an existing immutable ECR repository with the same
name as the service. The three credentials expire with the lab session: update
those of your environment before a merge into `qa`. Never commit or log their
values. They are available to any job that references the environment, so
repository administrators must restrict who can change workflows and run them.
Access to ECR and the right to use the lab credentials in GitHub Actions still
require confirmation in the lab. A failed copy can have already uploaded blobs
or a manifest before failing verification; retrying the same immutable tag
succeeds only when its digest matches.

After publishing, `cd.yml` creates or updates the environment: see
[continuous delivery](DEPLOY.md). The production environments (`MOD-*-PROD`) are
only used by the job described there.

Publication and manual recovery have been tested locally with mocked AWS
responses; execution against GitHub Actions and real ECR accounts still needs
verification.

### A laboratory started later

| Need | How |
| --- | --- |
| One image of a run of the last seven days | **Actions → CD · Republicar imagen**: branch `qa`, run ID, service and your laboratory. It copies the same scanned image |
| Every service | **Actions → CD**: branch `qa`, `ALL-SERVICES` and your laboratory. It builds and scans again |
| No laboratory received the images of a merge | Switch yours on, update your credentials and use **Re-run all jobs** on that run |

A rebuild of a commit has another digest, so a laboratory that already holds the
tag of that commit rejects it: tags are never overwritten. GitHub shows the
manual workflows only when their files exist on the default branch.

`CD · Republicar imagen` verifies that the original run belongs to
`cd.yml`, ran on `qa`, and that the service's build job completed
successfully, then downloads its image and scan identity and checks the digests
again.

Each `publication-<service>-<laboratory>-<commit SHA>` artifact contains the
commit, tag, laboratory, region, ECR image digest and scanned manifest digest,
without the account ID. The ECS deployment can reconstruct the image URI using
its own configured account and the recorded digest. Non-`qa` manual runs build
and scan but do not publish. ECR images use only the immutable commit SHA tag;
GitHub Releases maintains its version tags separately and runs independently.

## Start test

`.github/scripts/smoke-test-image.py` starts the image with the dependencies that
`compose.yml` declares for the service and waits until
`/actuator/health/readiness` answers `UP`. It runs after the security scan, before
the archive is kept for publication, and in the image check of pull requests. It
fails when the container stops, when the service is not
ready after four minutes, or when the service is not declared in `compose.yml`
under the name of its directory, with an `image` name and a published port.

It uses its own Compose project and removes it, with its data, at the end. To run
it locally after building the image, with other host ports if the local
environment is running:

```powershell
docker compose build identity-service
$env:IDENTITY_PORT = "18081"; $env:IDENTITY_DB_PORT = "15433"
python .github/scripts/smoke-test-image.py identity-service
```

## Security scan

`.github/scripts/scan-security.py` runs Trivy from its official container image,
pinned by digest. To update Trivy, review the release and its security
advisories, then change the version and the digest together.

| Gate | Where | Blocks |
| --- | --- | --- |
| Repository secrets | `ci.yml` (pull requests and reusable calls) | Any secret in the files tracked by Git |
| Image vulnerabilities | `cd.yml`, before the archive is uploaded | Nothing: it warns about `HIGH` or `CRITICAL` with a fix available |
| Image secrets | Same step, including the image configuration | Any secret |

The gates fail closed: if Trivy cannot finish, the job fails.

`cd.yml` passes `--report-only-vulnerabilities`: the image vulnerabilities do not
stop the delivery. They appear in the log, as a warning of the run, in the job
summary and in the reports, and whoever owns the service reviews and fixes them.
The vulnerability database changes every day, so an image without findings can
have them later. Without that option the script blocks on them.
`ci.yml` also runs `selftest`, which gives both gates input they must block.

To consume the OCI archive, the script extracts it, checks that its root digest
is the one reported by the build, verifies the SHA-256 of the manifests,
configuration and layers, requires a single `linux/amd64` image and scans that
manifest. The archive is not rebuilt or modified: the same file is uploaded
afterwards. The reports, including the archive checksum and the scanned manifest
digest in `image-identity.txt`, are kept for 14 days (7 days for the repository
report). Publication must keep that manifest digest.

### Exceptions

False positives or temporarily accepted risks go in
`.github/trivy/exceptions.json`, through a reviewed pull request:

```json
{
  "vulnerabilities": [
    {
      "id": "CVE-0000-00000",
      "statement": "Why it is accepted and the follow-up task (MPC-NNN)",
      "expired_at": "2027-01-31"
    }
  ],
  "secrets": []
}
```

- `id`, `statement` (one line) and `expired_at` are required. `paths` is
  optional; without it the exception applies to every file, so use it whenever
  possible.
- `expired_at` can be at most 90 days after the day of the scan. From that date
  the entry is not applied and the finding is reported again. Renewing it needs a
  change to this file.
- A missing field, an unknown field, invalid JSON or a longer duration stops the
  scan with an error.
- Every entry, active or expired, is printed in the log and the job summary and,
  when reports are requested, saved in `exceptions.txt`. In GitHub Actions,
  active entries also raise a warning. `selftest` never uses exceptions.

These checks do not decide whether an exception is justified, and a pull request
can also change the script or the workflows. Review every change to them. A real
secret is never ignored: revoke or rotate it first, because removing it from the
files does not remove it from the Git history.

Limits: the repository scan covers the current files, not the Git history. By
default Trivy skips secrets in tests, examples and Markdown;
`.github/trivy/secret.yaml` enables those places again. A secret scanner only
finds the patterns that its rules know.

Run the scans locally (they need Docker and download Trivy and its databases the
first time):

```sh
python .github/scripts/scan-security.py selftest
python .github/scripts/scan-security.py repo
docker buildx build --platform linux/amd64 -f services/identity-service/Dockerfile --output type=oci,dest=../identity-service.tar .
python .github/scripts/scan-security.py image ../identity-service.tar
```

The archive is written outside the repository, so it cannot be committed or
sent back into the build context.

This selector currently covers services with `build.gradle.kts`; image builds
for non-Gradle services need their own selection contract before being added.
Each service owner must also verify that its Dockerfile meets the documented
security and `linux/amd64` requirements.

`ci.yml` runs the script tests in every run, and `cd.yml` in its first job. Run
them locally:

```sh
python -m unittest discover -s .github/scripts/tests -v
```
