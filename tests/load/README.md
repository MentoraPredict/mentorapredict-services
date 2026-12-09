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
| `load` | 40 | 4 | 20 | 5 min | The thresholds below |
| `stress` | 40 to 160 | 4 to 16 | 20 to 80 | 16 min | The thresholds below. It doubles and quadruples the rate to find where the service stops answering in time |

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
`RNF-EFI-023`, scenario `PF-05` of DOC-CAL-04). Neither the local stack nor the Learner Lab can reach that, and
DOC-GES-02 and DOC-CAL-04 (section 6.5) run the first delivery at a reduced scale: about 50 simultaneous users
for 5 minutes. `load` is that reduced load. The latencies keep their full value; the rates are the part that
is scaled down. Do not present a pass here as proof of `RNF-EFI-021` or `RNF-EFI-023`, which need the
design-scale run of `RNF-EFI-034`.

## The account

`sign-in` and `authorized` need a real account of the installation, with the role `ADM` (the routes of the
`authorized` scenario require it) and a password that is **not temporary**: sign in once from the web and
choose a new one. In QA the administrator can sign in with a password only while the installation has
`IDN_ADMIN_PASSWORD_SIGN_IN=true`; the local stack has it on.

Five wrong passwords in a row lock the account for fifteen minutes, so `setup()` signs in once before the
load starts and stops with the reason if it fails. The scripts never send a wrong password.

Use a **dedicated account** and fictitious data. The `authorized` scenario keeps one session per VU open
until the end of the run; those sessions expire by themselves (14 days without use for `MOBILE`) and can be
revoked at once with `POST /v1/users/{userId}/session-revocations`. The `sign-in` scenario leaves none open.

## Variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `BASE_URL` | `http://localhost:8081` | `identity-service` or the API Gateway, with no trailing slash |
| `TARGET_ENV` | | Must be `qa` when `BASE_URL` is not local. Nothing else is accepted: never run it against production |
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

## Read the results with care

- A local run measures your machine and one container, not capacity. Do not use it to say how many users QA
  holds.
- The Learner Lab of QA is a small, shared environment: a `stress` run there finds its limit, not the
  one of production. Report the numbers with that context.
- The API Gateway throttles by itself: a `429` is an error in these tests on purpose.
- Not covered yet: redirect sign-in, emergency sessions, the write routes (accounts, roles) and the
  Keycloak configuration, which are rare or change data.
