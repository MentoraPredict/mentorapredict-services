# Continuous delivery

How a change reaches an environment after it is merged. Terraform creates the infrastructure **by
hand** ([first start of QA](../infra/guides/qa-first-start.md)); the workflows only replace the code
of what already runs.

| Part | Workflow | Starts with | What it does |
| --- | --- | --- | --- |
| Services of `services/` | `build-images.yml` | A push to `qa` | Tests, builds, scans, publishes and deploys the changed images |
| Keycloak and the authorizer | `cd.yml` | A push to `qa` that changes them | Builds, scans, publishes and deploys |
| Web | `cd.yml` of `mentorapredict-clients` | A push to `qa` there | Builds and copies it to its bucket |

## What a deployment can change

Only the image of an ECS service that `60-platform` already deployed. The workflow plans with the
state of that layer, and `qa_deploy_guard.py` refuses any plan that would change something else:
networks, variables of a task, secrets, the number of tasks. Those are changed by hand. ECS rolls
back a deployment that does not become healthy, and the job fails when that happens.

A service that is not deployed yet is skipped: the first time is always by hand.

Eureka belongs to `62-brokers`, so its image is published and not deployed: write its digest in
`qa.tfvars` of that layer and apply it by hand. Kafka, RabbitMQ and `n8n` also change only with
Terraform.

## Prepare a laboratory

1. Finish the first start of QA by hand and check that it works.
2. Keep the variables of `60-platform` in the state bucket, from the repository root. Repeat it after
   every manual apply of that layer:

   ```powershell
   .\infra\terraform\scripts\publish-deploy-config.ps1 -Bucket "<bucket of the state>"
   ```

3. In the GitHub environment `MOD-A-QA`, `MOD-B-QA` or `MOD-C-QA`, besides what
   [image builds](BUILD-IMAGES.md#qa-publication-configuration) lists:

| Name | Kind | Value |
| --- | --- | --- |
| `TF_STATE_BUCKET` | Variable | Bucket of the Terraform state. Without it nothing is deployed there |
| `AUTHORIZER_FUNCTION` | Variable | Name of the Lambda authorizer. Without it the authorizer is not deployed |

`PERMITIR_DESPLIEGUE_AWS` must be `true`, and the credentials of the session current: update them
before a merge into `qa`.

| State of a laboratory | Result |
| --- | --- |
| Switched off, no session or no `TF_STATE_BUCKET` | Skipped with a warning |
| Service not deployed yet, or already running that image | Left as it is |
| Credentials of another account, a plan with other changes, or a rollback | The job fails |

A manual apply of `60-platform` after a deployment must use the images that are running: copy them
from `terraform show` into `qa.tfvars` first, or the apply puts the older ones back.

## Go back

Run again the jobs of an earlier run of the workflow, within the seven days its images are kept. Or
write the earlier digest in `qa.tfvars` and apply `60-platform` by hand.

## Production

Production never builds: it receives the image that QA runs, with the same digest. The first start is
by hand, as in QA ([guide](../infra/guides/production-first-start.md)).

To promote, run the workflow `CD` on `main` with the name of the service, the tag of its image in QA
(`sha-` and seven characters) and the laboratory. The tag must come from a commit that is in `main`.
The image is copied to the registry of production and, when the service already runs there, deployed
with the rules of [what a deployment can change](#what-a-deployment-can-change).

Create the environment `MOD-A-PROD`, `MOD-B-PROD` or `MOD-C-PROD` with **a required reviewer**:
without one nobody approves the promotion.

| Name | Kind | Value |
| --- | --- | --- |
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`, `AWS_ACCOUNT_ID` | Secrets | Account of production |
| `SOURCE_AWS_ACCESS_KEY_ID`, `SOURCE_AWS_SECRET_ACCESS_KEY`, `SOURCE_AWS_SESSION_TOKEN`, `SOURCE_AWS_ACCOUNT_ID` | Secrets | Account of QA, to read its registry |
| `AWS_REGION`, `SOURCE_AWS_REGION` | Variables | Regions of production and QA |
| `PERMITIR_DESPLIEGUE_AWS` | Variable | `true` |
| `TF_STATE_BUCKET` | Variable | Bucket of the Terraform state of production |

Keep the variables of `60-platform` in that bucket with
`publish-deploy-config.ps1 -Bucket "<bucket>" -VarFile "prod.tfvars"`.

State: not verified. No workflow of this page has run against a real account.
