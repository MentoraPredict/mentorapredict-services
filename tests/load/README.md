# Load tests of module A

[k6](https://k6.io) tests for `identity-service` and, when the target is the API Gateway of QA, for the
`api-authorizer` that validates the tokens in front of it. One script, `module-a.js`, runs three scenarios
at the same time. Each one starts requests at a fixed rate, whatever the latency (`constant-arrival-rate`):
the question is "does the service hold N requests per second", not "how many users".

| Scenario | Requests | Why it is apart |
| --- | --- | --- |
| `public` | `GET /v1/login-methods` (60 %) and `GET /oauth2/jwks` (40 %), without a token | They are what every screen asks before anybody signs in |
| `sign-in` | A whole session per iteration: `POST /v1/sessions`, `/v1/sessions/renewal` and `/v1/sessions/closure` | The sign-in hashes the password (Argon2), so it measures CPU and gets a much lower rate. The session is closed at the end |
| `authorized` | `GET /v1/roles` and `GET /v1/permissions` with a bearer token | Goes through the authorizer in QA. Each VU signs in once and renews before the token expires, so the hash is not part of this load |

## Profiles

Requests per second at the base of each profile. `RATE_FACTOR` multiplies all of them.

| `PROFILE` | `public` | `sign-in` | `authorized` | Duration | Passes when |
| --- | --- | --- | --- | --- | --- |
| `smoke` (default) | 5 | 1 | 3 | 1 min | The thresholds below |
| `load` | 65 | 7 | 32 | 5 min | The thresholds below. 104 requests per second in all |
| `stress` | 65 to 260 | 7 to 28 | 32 to 128 | 16 min | The thresholds below. It doubles and quadruples the rate to find where the service stops answering in time |

Thresholds, all of them at the same time (a failed one ends k6 with a non-zero exit code). They come from the
non-functional requirements of **DOC-REQ-07** (Confluence), section 6:

| What | p95 | p99 | Requirement |
| --- | --- | --- | --- |
| Reads: `login-methods`, `jwks`, `roles`, `permissions` | 300 ms | 800 ms | `RNF-EFI-001`, `RNF-EFI-003` |
| Sign-in with a password (`POST /v1/sessions`) | 800 ms | 1.5 s | `RNF-EFI-004`, `RNF-EFI-003` |
| Renewal of a token (`POST /v1/sessions/renewal`) | 150 ms | 1.5 s | `RNF-EFI-005`, `RNF-EFI-003` |
| Closure of a session (`POST /v1/sessions/closure`) | 600 ms | 1.5 s | `RNF-EFI-002`, `RNF-EFI-003` |

- At least 99.5 % of the sign-ins succeed (`RNF-EFI-023`), and `http_req_failed` stays below 1 % overall
  (the 5xx limit of the reduced load of DOC-CAL-04, section 6.5). `checks` above 99 %.
- At most 5 % of the requests may stay unstarted for lack of a free VU (`dropped_iterations`): a run that
  could not reach its rate must not pass.
- To change a limit for one run: `P95_READ_MS`, `P95_WRITE_MS`, `P99_READ_MS`, `P99_WRITE_MS`, `P95_SIGN_IN_MS`
  and `P95_RENEWAL_MS`.

### Scale

The requirements are for the whole product: 2,000 requests per second in the peak hour, and 167 sign-ins per
second for 30 minutes with peaks of 830 per second at the start of the school year (`RNF-EFI-021`,
`RNF-EFI-023`, scenario `PF-05` of DOC-CAL-04). Neither the local stack nor the Learner Lab can reach that yet.
`load` is the part that belongs to `identity-service`: **104 requests per second**, the 5.2 % of the 2,000
that PF-A-01 of DOC-A-CAL-04 gives it. The latencies keep their full value; the rates are the part that is
scaled down. The sign-ins (7 per second, because each one hashes a password) are far below the 167 of
`RNF-EFI-023`. Do not present a pass here as proof of `RNF-EFI-021` or `RNF-EFI-023`, which need the
design-scale run of `RNF-EFI-034`.

**QA after each deployment.** The CD runs the `load` profile in QA at a factor of 0.25 (about 26 requests
per second in total): QA runs identity-service as one task of 2 vCPU, and the full profile (about 104
requests per second, with sign-ins of a single account that queue on its row in the database) is more than
it holds. With 0.5 vCPU its CPU reached 100 % at about 25 requests per second and the answers waited up to
the 29 seconds of the gateway. The repository variable `LOAD_RATE_FACTOR_QA` changes the factor.
Production keeps the factor 1.

To go up towards the design scale, run with a factor (`RATE_FACTOR`, or `factor_de_tasa` in the workflow):
2 gives 208 requests per second and 4 gives 416. **The API Gateway caps the whole installation** with its
usage plan (`usage_plans` in `.github/scripts/environment_layers.py`: 500 per second, burst of 1,000). A
request over that gets a `429`, which counts as an error here. Raise the plan together with the factor, and
only after the QA has shown it holds the step before.

## The account

`sign-in` and `authorized` need a real account of the installation, with the role `ADM` (the routes of the
`authorized` scenario require it) and a password that is **not temporary**: sign in once from the web and
choose a new one. In QA the administrator can sign in with a password only while the installation has
`IDN_ADMIN_PASSWORD_SIGN_IN=true`; the local stack has it on.

Five wrong passwords in a row lock the account for fifteen minutes, so `setup()` signs in once before the
load starts and stops with the reason if it fails. The scripts never send a wrong password.

Use a **dedicated account** and fictitious data. In QA and production it is `pruebascarga`, created by the deployment. The `authorized` scenario keeps one session per VU open
until the end of the run; those sessions expire by themselves (14 days without use for `MOBILE`) and can be
revoked at once with `POST /v1/users/{userId}/session-revocations`. The `sign-in` scenario leaves none open.

## Variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `BASE_URL` | `http://localhost:8081` | `identity-service` or the API Gateway, with no trailing slash |
| `TARGET_ENV` | | `qa` or `prod` when `BASE_URL` is not local; it names the environment, because the address does not. `prod` does not take `PROFILE=stress` |
| `LOAD_USERNAME`, `LOAD_PASSWORD` | | The account. Required unless `SCENARIOS=public` |
| `PROFILE` | `smoke` | `smoke`, `load` or `stress` |
| `SCENARIOS` | `public,sign-in,authorized` | A comma-separated subset |
| `RATE_FACTOR` | `1` | Multiplies every rate |
| `DURATION` | by profile | For `smoke` and `load`, for example `20s` |

## Run it

k6 1.x installed on the machine (`k6 version`). Pass the password through the environment, not as an
argument.

Against the local stack ([local first start](../../infra/guides/local-first-start.md)):

```powershell
$env:LOAD_USERNAME = "adminmentorapredict"
$env:LOAD_PASSWORD = "<the password you chose>"
k6 run tests/load/module-a.js
k6 run -e PROFILE=load --summary-export tests/load/results/load.json tests/load/module-a.js
```

Against QA, through the API Gateway ([QA first start](../../infra/guides/qa-first-start.md)):

```powershell
$url = terraform -chdir=infra\terraform\compositions\70-edge output -raw public_url
$env:LOAD_USERNAME = "<account of QA>"
$env:LOAD_PASSWORD = "<its password>"
k6 run -e BASE_URL=$url -e TARGET_ENV=qa -e PROFILE=load --summary-export tests/load/results/qa-load.json tests/load/module-a.js
```

`tests/load/results/` is ignored by git. To look at one scenario only: `-e SCENARIOS=public`.

## In GitHub Actions

The workflow `Load tests` (`.github/workflows/load-tests.yml`) runs `module-a.js` against the QA or the
production of a laboratory. The CI and the CD run it, and it can also be run alone (Actions > Load tests > Run
workflow, choosing `entorno`):

| Where | When | Environment |
| --- | --- | --- |
| Job `9. Pruebas de carga` of the CI (`ci.yml`) | Pull request to `qa` or `main`, and a manual run of the CI with `pruebas_de_carga` | `MOD-<lab>-QA` |
| Job `6. Pruebas de carga` of the CD (`cd.yml`) | After the deployment of QA, on every push to `qa` | `MOD-<lab>-QA` |
| The same job | After the deployment of production, on every push to `main` | `MOD-<lab>-PROD` |

All of them run the `load` profile (5 minutes). None is part of the pull requests to `dev`, and no other
job of the CI waits for job 9. The version is not tagged when the test after a deployment fails.

**What an environment needs: the secret `LOAD_PASSWORD`.** The rest is found by itself:

| What | Where it comes from |
| --- | --- |
| User name | `pruebascarga`, the administrator `identity-service` creates when the deployment gives it `LOAD_PASSWORD`. `LOAD_USERNAME` overrides it |
| Password | `LOAD_PASSWORD`: 12 to 128 characters, without the user name |
| Address | The API Gateway of the account of the laboratory, asked with its credentials (`AWS_*`, `AWS_REGION`, `PERMITIR_DESPLIEGUE_AWS` set to `true`). The variable `LOAD_BASE_URL` overrides it |

QA and production work the same way, each with its own password. The full checklist is in
[environment setup](../../.github/ENVIRONMENT-SETUP.md).

**Which laboratories are tested.** Job 9 tries A, B and C (`laboratorio` set to `TODOS`). A laboratory
without the password, without a deployed QA or whose session ended is skipped, saying why. A run
chosen for one laboratory, and production, test only that one.

**The run is red when it cannot test.** Manual and reusable runs fail when no laboratory could be tested. A PR to qa/main may continue when no QA is configured, with an explicit not-run notice; a deployed environment that does not answer still fails. It also fails when an
environment is deployed and does not answer `GET /v1/login-methods`, when k6 crosses a threshold,
when the inputs are wrong (an unknown profile or scenario, a factor that is not a positive number)
and when `LOAD_BASE_URL` is not an `https` address. A pass that tested nothing would hide a
laboratory that is off.

With `escenarios` set to `public` the account is not needed.

**Switch for production.** The repository variable `LOAD_TESTS_PROD` (**Settings > Secrets and variables >
Actions > Variables**) is on unless it is set to `false`. With `false`, the load tests of production do not run
after the deployment, and a direct run with `entorno=prod` is skipped. For PRs, unconfigured QA is reported as not run; manual runs still require a tested laboratory.

**Production** runs the same `load` test as QA. `lib/config.js` and the script of the workflow refuse
`stress` there, because it looks for the limit of the service. The job waits for the reviewers of `MOD-<lab>-PROD` and does not start without them.
It runs the same scenarios as QA, with `pruebascarga`, and leaves the sessions of `authorized` open. This
is **provisional**, only while production holds fictitious data and until the team confirms whether it keeps
load tests at all.

Inputs: `laboratorio` (`TODOS` by default, A, B or C), `entorno` (`qa` or `prod`), `guion` (`tests/load/module-a.js` by default;
another module adds its own script under `tests/load` and names it here, with no copy of the workflow),
`perfil` (`smoke` by default), `escenarios` and `factor_de_tasa` (`RATE_FACTOR`). The result of k6 is in the
summary of the run and, as `summary.json`, in the artifact `load-tests-<qa|prod>-<lab>` of each laboratory
tested, for 14 days. One run
per laboratory and environment at a time. `smoke` takes about a minute; `stress` takes 16 and the job stops
at 30.

## Read the results with care

- A local run measures your machine and one container, not capacity. Do not use it to say how many users QA
  holds.
- The Learner Lab of QA is a small, shared environment: a `stress` run there finds its limit, not the
  one of production. Report the numbers with that context.
- The API Gateway throttles by itself: a `429` is an error in these tests on purpose.
- Not covered yet: redirect sign-in, emergency sessions, the write routes (accounts, roles) and the
  Keycloak configuration, which are rare or change data.


## Module B in the shared workflow (MPC-734)

Choose `modulo=B` in Load tests or `modulo_carga=B` in manual/reusable CI. The default remains module A. Module B uses `query,list,isolation` unless selected explicitly, with 50 total VUs for five minutes in load; production accepts only smoke reads and the existing production environment review. The actual authorization, synthetic fixtures, tenant separation and Gateway routes must be approved and verified for each deployment. The selection does not provision or invent them. `RATE_FACTOR` affects only module A.

In each GitHub environment configure secrets `LOAD_B_USERNAME_A`, `LOAD_B_PASSWORD_A`, `LOAD_B_USERNAME_B`, `LOAD_B_PASSWORD_B`, `LOAD_B_TENANT_A`, `LOAD_B_TENANT_B` and `LOAD_B_FIXTURE_JSON`. The JSON is the private export from the MPC-730 inventory, with A and B arrays of 100 distinct UUIDs. Never use rector. The precheck requires distinct authoritative tenant UUIDs and all 200 distinct fixture IDs. Optional variables `LOAD_B_PEO_URL`, `LOAD_B_IDENTITY_URL_A`, `LOAD_B_IDENTITY_URL_B` override the discovered `LOAD_BASE_URL` Gateway; they must be HTTPS and may include a Gateway stage path. If all routes use the same Gateway, omit the overrides. Optional secret `LOAD_B_CA_PEM` adds a verified public CA to the runner process trust bundle without disabling TLS. Fixture, CA bundle and raw k6 output stay in runner temporary files and are removed; only whitelisted numeric aggregate metrics are uploaded. The CI summary includes per-operation sample counts and p50/p95/p99.

The current integrated academic authorization is synthetic-local only, so ACA QA/PROD remains blocked. If a future deployment has a separately approved remote policy and fixture contract, the environment owner may set variable `LOAD_B_ACA_POLICY_APPROVED=yes` and `LOAD_B_ACA_TENANT_ALIAS=A` or `B`, plus secrets `LOAD_B_ACA_PERIOD_ID`, `LOAD_B_ACA_LEVEL_ID`, `LOAD_B_ACA_COURSE_ID` and `LOAD_B_ACA_GROUP_ID`. This selects `aca_periods`, `aca_structure` or `aca_pagination` but grants no permission: PEO/ACA still authorize each request. Remote `aca_denial` remains blocked because its expected multi-tenant denial contract is not approved. PEO writes are also blocked until durable reconciliation and integrity oracles are approved. The workflow does not claim those checks ran. A PR may report unconfigured QA as not run; manual and deployment-triggered runs still fail if no laboratory is tested. No QA/PROD k6 execution was performed while preparing this integration.
