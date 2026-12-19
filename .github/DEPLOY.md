# Continuous delivery

The workflow `CD` (`workflows/cd.yml`) creates and updates the environments in AWS with Terraform.

| When | What it does |
| --- | --- |
| A merge into `qa` | Builds, scans and publishes the images that some laboratory does not have yet for that code (it asks ECR first), and creates or updates the whole QA of each laboratory that allows it |
| A merge into `main` | Waits for an approval, then creates or updates production with the images that QA published |

The web is published by the `cd.yml` of `mentorapredict-clients`.

**State: written, never run against a real account.** Expect to fix things on the first run.

## What it creates

In this order, one Terraform state per layer, the same layers as the
[manual guide of QA](../infra/guides/qa-first-start.md):

1. The state bucket and its KMS key, and the image repositories.
2. Network, bastion, the databases of `identity-service`, Keycloak, `tenant-service` and
   `audit-service`, and Valkey.
3. Secrets, API key, bucket of the web and database roles.
4. `identity-service`, Keycloak, `tenant-service`, `audit-service`, the internal ALB, API Gateway
   and the authorizer.
5. Kafka, RabbitMQ, Eureka and `n8n`. Production runs three nodes of each broker. The first time,
   the services are applied again with the address of Kafka, which turns their events on.
6. A check that `tenant-service` wrote the state of the institution, the address of the Keycloak
   console, and a check that the API and the sign-in answer.
7. Only in production, the [backups of the databases](../infra/terraform/compositions/68-backups/README.md)
   with their copy in `us-west-2`. The images and the secrets are replicated there too.

## What a later merge changes

Only what differs from the state. A merge that changes one service replaces the tasks of that
service; a changed setting updates its resource. Some changes make Terraform recreate that resource.
A plan that would destroy or replace a database, a volume, a bucket, a secret, a load balancer, the
network or the API stops the run before applying that layer: review it and apply it by hand.

Everything is created again only without the state: a new or reset laboratory, another account or
another state bucket.

## Configure QA

The checklist of what to set, once and each time, is [environment setup](ENVIRONMENT-SETUP.md).

In the GitHub environment `MOD-A-QA`, `MOD-B-QA` or `MOD-C-QA`, besides what
[image builds](BUILD-IMAGES.md#qa-publication-configuration) lists:

| Name | Kind | Value |
| --- | --- | --- |
| `FIRST_ADMINISTRATOR_PASSWORD` | Secret | Temporary password of `adminmentorapredict`: 12 characters or more, without the user name. It is changed on the first sign-in |
| `TF_STATE_BUCKET` | Variable, optional | Default `mentora-qa-state-<account>-<region>` |
| `WEB_BUCKET` | Variable, optional | Default `mentora-qa-web-<account>-<region>` |
| `COST_CENTER` | Variable, optional | Budget code of the tags. Default `academico` |
| `LOAD_PASSWORD` | Secret | Password of `pruebascarga`, the account of the load tests, which `identity-service` creates. 12 to 128 characters. The job `6. Pruebas de carga` runs after each deployment and is red when no laboratory could be tested, so set it before the merge. See [tests/load](../tests/load/README.md#in-github-actions) |

`PERMITIR_DESPLIEGUE_AWS` must be `true`. Then, **before each merge**: start the laboratory and
update the three credentials of its session in the environment. A laboratory that is off, or whose
session ended, is skipped with a warning.

For the first shared platform deployment in laboratory B, a manual `qa` run can select
`servicio=PLATFORM` and `laboratorio=B`. Set `MODULE_B_DEPLOY=false` explicitly in `MOD-B-QA`.
This builds, scans and publishes Identity, Eureka and Keycloak, then requires all three publication
records for the current commit before deploying. The existing platform deployment also provisions
its shared brokers and n8n. Pushes, individual selections and `ALL-SERVICES` retain their behavior.

A first start can take more than an hour, and the session of a laboratory lasts four: start it right
before the merge. If the session ends halfway, update the credentials and **Re-run failed jobs**.

NAT gateways, load balancers, databases and instances cost credits while they exist.

## Configure production

Create the environment `MOD-A-PROD`, `MOD-B-PROD` or `MOD-C-PROD` with **required reviewers**; the
workflow refuses to deploy without them. Set the repository variable `PRODUCTION_LAB` to its letter
when it is not `A`.

It takes the names of QA (`AWS_*`, `AWS_REGION`, `PERMITIR_DESPLIEGUE_AWS`, a new
`FIRST_ADMINISTRATOR_PASSWORD`, another `LOAD_PASSWORD`, and the optional ones), plus the registry of QA, where the images
come from:

| Name | Kind | Value |
| --- | --- | --- |
| `SOURCE_AWS_ACCESS_KEY_ID`, `SOURCE_AWS_SECRET_ACCESS_KEY`, `SOURCE_AWS_SESSION_TOKEN`, `SOURCE_AWS_ACCOUNT_ID` | Secrets | Account of QA |
| `SOURCE_AWS_REGION` | Variable | Region of QA |

Production never builds the services: it takes the images that QA published from the same code, with
the same digest. A merge into `main` of code that QA never published fails.

Production in a Learner Lab has two zones, Aurora, a Valkey replica, three nodes of each broker and
two tasks of `identity-service` and Keycloak. It is **not ready for real data**: it has no domain, no
WAF and no authentication in the brokers (see the
[production guide](../infra/guides/production-first-start.md)). Rebuilding it in another region is in
the [recovery guide](../infra/guides/recovery.md), not rehearsed yet.

## After the first start

- Public address: in the console of API Gateway, the API `mp-...-api`, stage `qa` or `prod`. The run
  does not print it, because the logs of this repository are public. The web needs it, with its
  bucket, to be published from `mentorapredict-clients`.
- Sign in with `adminmentorapredict`, its user name and password: the first time it asks for a new
  one. There is no second factor until MPC-84, in QA nor in production.
- The console of Keycloak and `n8n` are reached only through the bastion, as in the manual guide. The
  password of the console is the secret `mp-qa/keycloak/console-password`.

## Go back

Revert the change in `qa` or `main`: an image published from the earlier code is used again.

The workflow does not read `.tfvars` files; a setting that must change goes in
`scripts/environment_layers.py`. A layer applied by hand afterwards must use the same values, or it
undoes them.
