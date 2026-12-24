# tenant-service

The module A service that holds the institution as a customer: its data, the modules it
contracted and the lifecycle that decides whether its people can use the platform (TEN, level 1).
It installs the institution from the installation that
[identity-service](../identity-service/README.md) announces (MPC-672), lets the administrator read
and correct its data with a history of every change, writes the state of the institution that the
services check tokens against, and lets the administrator turn its modules on and off, publishing an
event for each change (MPC-153, MPC-157, MPC-655). Parameters and suspension come in later tasks;
see [Not built yet](#not-built-yet).

## One institution per installation

Each installation serves a single institution, and its identifier is the one identity-service
generates (`idn.installation`). This service does not generate it: on every turn it reads
`mp:authz:v1:installation` from Valkey ([authorization state contract](../../libs/contracts/identity/authorization-state-contract.md)) and, the first time,
creates its own copy in `ten.installation` so that a restart does not depend on Valkey. If the
database already holds another identifier than the one Valkey announces, it refuses to publish.

A new institution has the name `Institución sin nombre` (`TEN_INITIAL_INSTITUTION_NAME`), no
AMIE, funding, regime, district or area, status `ACTIVE`, and every module contracted and on except
MOD-09 (pensions), which is contracted and off. An installation without AMIE is allowed: the
administrator writes it later with `PATCH /v1/institution`, can correct it afterwards, but cannot
erase it.

## API

The contract is [`tenant-service.yaml`](../../libs/contracts/openapi/tenant-service.yaml); the build
generates the interfaces the controllers implement. Every route needs a token whose `tid` is the
identifier of the installation, and most ask for the role `ADM`; any other route is denied.

| Route | Who | What it does |
| --- | --- | --- |
| `GET /v1/institution` | `ADM` | Reads the data of the institution |
| `PATCH /v1/institution` | `ADM` | Completes or corrects the fields sent (the one that completes the data registers the institution); each changed field is written to `ten.institution_history` with its author (the `sub` of the token, when it is an identifier) and its previous value |
| `GET /v1/modules` | any user of the institution | The name of the institution and the codes of the modules that are on (MPC-655) |
| `GET /v1/module-settings` | `ADM` | Every module with `contracted`, `enabled`, `mandatory` and the modules it `requires` |
| `PUT /v1/modules/{code}` | `ADM` | Turns a module on or off with `{"enabled": true}` (MPC-153, MPC-157) |

`PATCH /v1/institution` answers `409` with `code: FUNDING_CONFLICTS_WITH_MODULE` when the new funding
does not allow a module that is on. While the service has no installed institution the routes
answer `503`.

The role `ADM` opens the administrator routes and a denial of identity-service closes them again
(MPC-274): `GET /v1/institution` asks for `ten.institution.read`, `GET /v1/module-settings` for
`ten.module.read`, and the writes of the institution, its modules and its parameters for
`ten.institution.update`. The service asks identity-service with the token of the user and keeps
the answer for a minute. When it cannot know, the route is closed. What any member reads needs no
permission. Without `MENTORA_PERMISSIONS_IDENTITY_URL` only the roles decide, and the service says
so in its log when it starts.

### Rules of the modules

`PUT /v1/modules/{code}` applies them under a lock of the modules and the funding, so two requests
cannot break one together. The change, its history entry (`subject` `MODULE`, the code as `field`,
`true` or `false` as values) and its event are saved in one transaction.

| Answer | When |
| --- | --- |
| `200` | The module is as asked, whether it changed or it already was (then nothing is written nor published) |
| `403` `NOT_CONTRACTED` | The institution did not contract a module that was asked to be on |
| `404` | The code is not in the catalogue |
| `409` `MANDATORY_MODULE` | MOD-01, MOD-03, MOD-04 and MOD-14 cannot be turned off |
| `409` `MISSING_DEPENDENCY` | The modules it needs are off (`modules` lists them): MOD-07 needs MOD-04; MOD-15 needs MOD-01, MOD-03 and MOD-14 |
| `409` `NOT_ALLOWED_FOR_FUNDING` | Pensions (MOD-09) only with a registered funding of `PARTICULAR` or `FISCOMISIONAL` |

The `409` body is `application/problem+json` with `code` and, for dependencies, `modules`.

### Parameters with a start date

A parameter is changed by adding a version that starts on a later day; nothing is updated, so the
value any past day had is always answered (MPC-155). The day a version stops is derived: the day
before the next one starts. Days are those of `America/Guayaquil`, not UTC.

| Route | Who | What |
| --- | --- | --- |
| `GET /v1/parameters` | any user of the institution | The value in force today of each parameter |
| `GET /v1/parameters/{code}?at=` | any user of the institution | The value in force on a day (today by default); `404` for an unknown code or a day before the first version |
| `PUT /v1/parameters/{code}` | `ADM` | Adds `{value, validFrom, supportingDocument?}`; the document is free text of 1 to 200 characters |
| `GET /v1/parameters/{code}/history` | `ADM` | Every version with who wrote it, when, and the day it stops; the archived ones come marked with `archivedBy` and `archivedAt` |
| `POST /v1/parameters/{code}/versions/{validFrom}/archive` | `ADM` | Archives a version that has not started (MPC-719); `404` when no version starts that day, `409` `VERSION_NOT_SCHEDULED` when it already rules |

`PUT` answers `409` with `VALID_FROM_IN_THE_PAST` when `validFrom` is before today and with
`VALID_FROM_NOT_AFTER_LATEST` when it does not come after the start of the last version, so the
history stays a line. A version added by mistake is archived, not removed: it stays in the history
(`ten.parameter_version_archive` holds who archived it and when), stops counting as in force, as
scheduled and for that order, and a corrected one can start the same day. Each institution starts with a version from `2000-01-01` with the initial
value of the parameter (`GRADING_PERIODS`: 3 `TRIMESTRAL`), so any day answers.

### Grading periods (HU-TEN-005)

`GRADING_PERIODS` is the first parameter: how many periods the school year has and of which type
(`BIMESTRAL`, `TRIMESTRAL`, `QUIMESTRAL` or `OTRO`). What an institution may choose depends on three
fields of its data: `funding`, `educationModel` (`HISPANA` or `INTERCULTURAL_BILINGUE`) and
`offerType` (`ORDINARIA` or `EXTRAORDINARIA`). The last two are optional; empty counts as the
national model and the ordinary offer.

| Institution | Periods |
| --- | --- |
| Public (`FISCAL`), national model, ordinary offer | exactly 3 (`PERIODS_MUST_BE_THREE`) |
| Public, intercultural bilingual or extraordinary | 2 to 12 |
| `FISCOMISIONAL`, `MUNICIPAL` or `PARTICULAR` | 2 to 12 (`PERIODS_OUT_OF_RANGE`) |
| Funding not registered | none (`FUNDING_NOT_REGISTERED`) |

The maximum of 12 is a technical limit, not a rule of the Ministry. A change of periods has to start
after today (`VALID_FROM_NOT_AFTER_TODAY`): it rules a coming school year. The other way round,
`PATCH /v1/institution` answers `409` with `CLASSIFICATION_CONFLICTS_WITH_PERIODS` when the new data
makes the institution an ordinary public school while the periods in force today are not 3; a
scheduled version does not count. Both rules are checked in the transaction that holds the lock of
the institution.

A new institution starts as a public school (`FISCAL`), so it is an ordinary public school with the
three terms it has from the start; its administrator changes the funding if it is another. Pensions
(MOD-09) stay off until the funding is `FISCOMISIONAL` or `PARTICULAR`.

### Registration of the institution (HU-TEN-001)

The institution exists from the installation, so there is no request to create it: it is
**registered** by the `PATCH /v1/institution` that leaves the AMIE, the funding, the regime, the
district and the area written. In that transaction the service sets `registered_at` (answered as
`registeredAt`) and leaves `EVT-TEN-InstitucionCreada` in the outbox; later corrections do not repeat
it, even when two arrive at the same time. The event carries the AMIE, the name, the contracted
modules and the day of the registration; `plan` and `ubicacionDatos` are absent until the platform
has those catalogues. The first administrator is not created here: identity-service does it when it
installs. See [institution-events-v1.md](../../libs/contracts/tenant/institution-events-v1.md).

### Events

`EVT-TEN-ModuloActivado` and `EVT-TEN-ModuloDesactivado` go to the topic `mp.a.modulo.v1` on every
module change (see [module-events-v1.md](../../libs/contracts/tenant/module-events-v1.md)), and
`EVT-TEN-InstitucionCreada` goes to `mp.a.institucion.v1`. So does `EVT-TEN-ParametroModificado`,
when a version of a parameter is added or archived, with the value before and after. All of them go
through the outbox table `ten.event_outbox`: a relay sends the pending ones oldest first and marks each one only after Kafka
acknowledged it. The relay is off unless `TEN_EVENTS_ENABLED` is `true`; until then the events wait
in the table.

## Timeouts, retries and circuit breakers

Search the code for `Resilience (` to find where each one is applied.

- **Valkey** (`ValkeyConnection`): 2 s to connect and 2 s for each command. The
  circuit breaker opens when half of the last 10 calls (5 at least) failed, for
  5 s, and then 2 calls try it again; an error that Valkey answers does not
  count. While it is open a call fails as when Valkey cannot be reached. There is
  no retry here: the synchronization repeats on its next turn.
- **Permissions of identity-service** (`libs/platform`): 1 s to connect and 2 s
  for each answer, one more attempt after a connection failure, a timeout or a
  `5xx`, and a circuit breaker that stays open 10 s. While it cannot know, the
  route is closed. The values are in the documentation of the package
  `ec.edu.mentora.platform.permission`.

## Packages

NullAway checks everything under `ec.edu.mentora.tenant` (see `build.gradle.kts`).

| Package (under `ec.edu.mentora.tenant`) | What it holds |
| --- | --- |
| `domain.institution` | The institution, its data and corrections, the module catalogue, the rules of the modules and the funding rule |
| `domain.parameter` | The parameters, their versions and history, and the rule that says when a version may be added |
| `application.port.in` | What the service offers: read and correct the institution, turn modules on and off, install and publish it |
| `application.port.out` | What it needs: the database, the installation announced by identity-service, the authorization state and the module events |
| `application.institution` | The use cases |
| `infrastructure.persistence` | PostgreSQL adapter, under row level security, and the outbox of events |
| `infrastructure.messaging` | Publishes the module events to Kafka and repeats the delivery |
| `infrastructure.valkey` | Reads the installation, writes `mp:authz:v1:institution:<tid>` and repeats it |
| `infrastructure.config` | Wiring of the use cases |
| `interfaces.rest` | The HTTP API; the generated interfaces and models are in `interfaces.rest.api` and `interfaces.rest.model` |
| `interfaces.security` | Tokens of Keycloak and of identity-service, roles and the tenant of each request |

## Run locally

Requirements: JDK 21 and Docker Desktop. The service needs the installation that identity-service
writes to Valkey, so start identity-service with `IDN_AUTHORIZATION_STATE_PUBLISH_ENABLED=true` (set it in `.env`)
and the `authorization-state` profile. From the repository root:

```powershell
docker compose --profile authorization-state up -d --wait identity-service identity-valkey
docker compose --profile tenant --profile authorization-state up -d --wait tenant-service
```

`http://localhost:8100/actuator/health` answers when it is ready (`TENANT_PORT` changes the port).
To run it outside Compose, start only the databases and give it the Valkey of identity:

```powershell
docker compose --profile tenant --profile authorization-state up -d tenant-postgres identity-valkey
.\gradlew.bat :services:tenant-service:bootRun --args="--spring.profiles.active=dev"
```

The local database `tenant` listens on `5435` (`TENANT_DB_PORT`). Flyway connects as
`ten_migrator` and prepares the `ten` schema; the service connects as `ten_app`, which cannot create
objects, cannot change or remove history and cannot bypass row security. These passwords are only
for development. QA and production supply `DB_URL`, `DB_USER`, `DB_PASSWORD`, `DB_MIGRATION_USER`
and `DB_MIGRATION_PASSWORD` (and optionally `DB_MIGRATION_URL`) through their environment; the roles
and the database exist before Flyway runs.

| Variable | Default | What it sets |
| --- | --- | --- |
| `TEN_VALKEY_URL` | `redis://localhost:6380` | The Valkey of the authorization state, written and read here; it may carry a password |
| `MENTORA_AUTHORIZATION_STATE_ENABLED` | `true`, `false` in `dev` | Whether this service checks tokens against the authorization state |
| `TEN_TOKEN_ISSUER` / `TEN_TOKEN_JWKS_URI` | empty | Keycloak. Without an issuer every token is rejected |
| `TEN_IDENTITY_ISSUER` / `TEN_IDENTITY_JWKS_URI` | empty | Tokens that identity-service signs, with its `/oauth2/jwks` |
| `TEN_INITIAL_INSTITUTION_NAME` | `Institución sin nombre` | Name until the administrator corrects it |
| `TEN_SYNC_DELAY_MS` | `5000` | How often the institution is installed, if missing, and its state is written again |
| `TEN_EVENTS_ENABLED` | `false` | Turns on the delivery of the events; the changes are saved either way |
| `TEN_KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | The Kafka brokers of the events |
| `MENTORA_PERMISSIONS_IDENTITY_URL` | empty (`dev`: `http://localhost:8081`) | identity-service, to ask for the denials of each user |

In Compose the events are on and go to the broker at `kafka:29092`. With `bootRun`, add
`TEN_EVENTS_ENABLED=true` and start `docker compose up -d kafka`.

## Tests

```powershell
.\gradlew.bat :services:tenant-service:spotlessApply :services:tenant-service:build
.\gradlew.bat :services:tenant-service:integrationTest
```

`build` runs the unit, component and architecture tests without Docker. `integrationTest` needs
Docker: PostgreSQL with the restricted roles (including that one institution cannot see another and
that history cannot be changed), the change of a module with its history and its event, the
outbox that only the relay can mark, and a real Valkey for the keys of the authorization state contract.
The events are tested against a real Kafka broker (Testcontainers, `EventsKafkaIT`): their
envelope, key and order, and what happens when the broker does not answer.

## Not built yet

- The catalogue of modules in `ModuleCatalogue` (mandatory modules and dependencies included) comes
  from the demo of the web application and still has to be confirmed against RN-107 of DOC-REQ-04.
  Every module that another one needs is mandatory today, so the rule that would forbid turning off
  a module while others use it has no case to apply to and is not written.
- Suspension, reactivation and its events (HU-TEN-006): `status` is always `ACTIVE` today.
- `parametros` of the activation event, and the `plan` and `ubicacionDatos` of the registration
  event.
- A first deployment in QA: the pipeline and the Terraform deploy the service (MPC-706), but they
  have not been run against an account.
