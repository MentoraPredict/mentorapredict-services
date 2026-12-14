# Setting up the environment of a laboratory

Checklist for the owner of a Learner Lab. Each person keeps the settings of their own laboratory in
their own GitHub environment: `MOD-A-QA`, `MOD-B-QA` or `MOD-C-QA`, under **Settings >
Environments**. What the workflows do with them is in [continuous delivery](DEPLOY.md).

**Never write a value in this repository: it is public.** A *secret* is hidden and cannot be read
back; a *variable* is visible, also in the logs.

## Once

| Name | Kind | Value |
| --- | --- | --- |
| `AWS_ACCOUNT_ID` | Secret | The 12 digits of the account. Change it only with a new laboratory |
| `AWS_REGION` | Variable | `us-east-1` or `us-west-2` |
| `PERMITIR_DESPLIEGUE_AWS` | Variable | `true`. Any other value, or none, leaves the account untouched |
| `FIRST_ADMINISTRATOR_PASSWORD` | Secret | Invented by you: 12 to 128 characters, without `adminmentorapredict`. Temporary: the first sign-in asks for a new one |
| `LOAD_PASSWORD` | Secret | Invented by you: 12 to 128 characters, without `pruebascarga`. For the load tests |

The **new** password you choose at the first sign-in as `adminmentorapredict` follows another rule:
8 to 128 characters, without the user name, and not a common or compromised one.

## Each time you start the laboratory

Copy the three credentials of the session into these secrets, before the merge into `qa` and before
a pull request to `qa` or `main` that must run the load tests:

| Name | Kind |
| --- | --- |
| `AWS_ACCESS_KEY_ID` | Secret |
| `AWS_SECRET_ACCESS_KEY` | Secret |
| `AWS_SESSION_TOKEN` | Secret |

## Static security analysis

SonarQube runs in a laboratory of its own; how to load it is in
[`infra/sonarqube`](../infra/sonarqube/README.md). Each of `MOD-A-QA`, `MOD-B-QA` and `MOD-C-QA`
that has one holds:

| Name | Kind | Value |
| --- | --- | --- |
| `SONAR_ENABLED` | Variable | `true`. Without it, CI does not use this environment |
| `SONAR_HOST_URL` | Variable | The `https` address that the server printed |
| `SONAR_TOKEN` | Secret | The token that the server printed |

CI analyzes once, with the first of A, B and C that is enabled and whose server answers.

## Do not create

The workflows work without them.

| Name | Without it |
| --- | --- |
| `TF_STATE_BUCKET` | The Terraform state goes to `mentora-qa-state-<account>-<region>` |
| `WEB_BUCKET` | The web goes to `mentora-qa-web-<account>-<region>` |
| `COST_CENTER` | The resources are tagged `academico` |
| `LOAD_BASE_URL` | The load tests ask the laboratory for the address of its API |
| `LOAD_USERNAME` | The load tests use `pruebascarga`, the account the deployment creates |

## The account of the load tests

The deployment of QA, and the one of production, gives `identity-service` the value of
`LOAD_PASSWORD` of its environment, and the service creates the administrator `pruebascarga` with it
when it starts. Nothing to do by hand, also after a new or reset laboratory.

Unlike the password of `adminmentorapredict`, this one is **not temporary**: nobody is asked to change
it, and `pruebascarga` signs in with the value of `LOAD_PASSWORD` as it is.

Without `LOAD_PASSWORD` there is no account and that environment is skipped by the load tests. The CD
runs them after every deployment of QA, so a push to `qa` with no laboratory that has the password ends red
and the version is not tagged.

**The password is the first one deployed.** Changing the secret later does not change the account,
and the deployment warns about it. To change it, either rebuild the environment, or change it in the three places:
the account (`POST /v1/password-changes`), the secret `mp-<qa|prod>/identity-service/load-test-password`
of Secrets Manager and `LOAD_PASSWORD` in GitHub.

## Production

Production has its own environment, `MOD-<lab>-PROD`, with required reviewers: what it takes is in
[continuous delivery](DEPLOY.md#configure-production). Its `FIRST_ADMINISTRATOR_PASSWORD` is another
one.

Set `LOAD_PASSWORD` there too, with **another value than in QA**. After a deployment, production runs
the same load tests as QA with the same account name. Without the secret that job is red. The
repository variable `LOAD_TESTS_PROD` (**Settings > Secrets and variables > Actions > Variables**) is
optional: the tests run unless you create it with the value `false`.

**Provisional, and only while production is a laboratory with fictitious data.** `pruebascarga` is an
administrator with a fixed password, reachable from the internet. It must be removed before real data.
The team has yet to confirm whether production keeps load tests at all: if not, the account goes too.
An account already created stays until its role is withdrawn or production is rebuilt.

## Branch rules of the environments

The environments have none today. If you add one, allow `qa` **and** `refs/pull/*/merge`, or the load
tests of a pull request cannot use the environment.
