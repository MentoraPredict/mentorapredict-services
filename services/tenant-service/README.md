# tenant-service

The module A service that holds the institution as a customer: its data, the modules it
contracted and the lifecycle that decides whether its people can use the platform (TEN, level 1).
This is its base (MPC-672): it installs the institution from the installation that
[identity-service](../identity-service/README.md) announces, lets the administrator read and
correct its data with a history of every change, and writes the state of the institution that the
API Gateway authorizer reads. The routes of modules (MPC-153, MPC-157, MPC-655), parameters,
suspension and events come in later tasks; see [Not built yet](#not-built-yet).

## One institution per installation

Each installation serves a single institution, and its identifier is the one identity-service
generates (`idn.installation`). This service does not generate it: on every turn it reads
`mp:authz:v1:installation` from Valkey (authorizer contract, section Valkey) and, the first time,
creates its own copy in `ten.installation` so that a restart does not depend on Valkey. If the
database already holds another identifier than the one Valkey announces, it refuses to publish.

A new institution has the name `Institución sin nombre` (`TEN_INITIAL_INSTITUTION_NAME`), no
AMIE, funding, regime, district or area, status `ACTIVE`, and every module contracted and on except
MOD-09 (pensions), which is contracted and off. An installation without AMIE is allowed: the
administrator writes it later with `PATCH /v1/institution`, can correct it afterwards, but cannot
erase it.

## API

The contract is [`tenant-service.yaml`](../../libs/contracts/openapi/tenant-service.yaml); the build
generates the interfaces the controllers implement. Every route asks for the role `ADM` in a token
whose `tid` is the identifier of the installation; any other route is denied.

| Route | What it does |
| --- | --- |
| `GET /v1/institution` | Reads the data of the institution |
| `PATCH /v1/institution` | Corrects the fields sent; each changed field is written to `ten.institution_history` with its author (the `sub` of the token, when it is an identifier) and its previous value |

`PATCH` answers `409` with `code: FUNDING_CONFLICTS_WITH_MODULE` when the new funding does not allow
a module that is on (pensions need `FISCOMISIONAL` or `PARTICULAR`). While the service has no
installed institution the routes answer `503`.

## Packages

NullAway checks everything under `ec.edu.mentora.tenant` (see `build.gradle.kts`).

| Package (under `ec.edu.mentora.tenant`) | What it holds |
| --- | --- |
| `domain.institution` | The institution, its data and corrections, the module catalogue and the funding rule |
| `application.port.in` | What the service offers: read and correct the institution, install and publish it |
| `application.port.out` | What it needs: the database, the installation announced by identity-service and the state for the authorizer |
| `application.institution` | The use cases |
| `infrastructure.persistence` | PostgreSQL adapter, under row level security |
| `infrastructure.valkey` | Reads the installation, writes `mp:authz:v1:institution:<tid>` and repeats it |
| `infrastructure.config` | Wiring of the use cases |
| `interfaces.rest` | The HTTP API; the generated interfaces and models are in `interfaces.rest.api` and `interfaces.rest.model` |
| `interfaces.security` | Tokens of Keycloak and of identity-service, roles and the tenant of each request |

## Run locally

Requirements: JDK 21 and Docker Desktop. The service needs the installation that identity-service
writes to Valkey, so start identity-service with `IDN_AUTHORIZER_ENABLED=true` (set it in `.env`)
and the `authorizer` profile. From the repository root:

```powershell
docker compose --profile authorizer up -d --wait identity-service identity-valkey
docker compose --profile tenant --profile authorizer up -d --wait tenant-service
```

`http://localhost:8100/actuator/health` answers when it is ready (`TENANT_PORT` changes the port).
To run it outside Compose, start only the databases and give it the Valkey of identity:

```powershell
docker compose --profile tenant --profile authorizer up -d tenant-postgres identity-valkey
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
| `TEN_VALKEY_URL` | `redis://localhost:6380` | The Valkey the authorizer reads; it may carry a password |
| `TEN_TOKEN_ISSUER` / `TEN_TOKEN_JWKS_URI` | empty | Keycloak. Without an issuer every token is rejected |
| `TEN_IDENTITY_ISSUER` / `TEN_IDENTITY_JWKS_URI` | empty | Tokens that identity-service signs, with its `/oauth2/jwks` |
| `TEN_INITIAL_INSTITUTION_NAME` | `Institución sin nombre` | Name until the administrator corrects it |
| `TEN_SYNC_DELAY_MS` | `5000` | How often the institution is installed, if missing, and its state is written again |

## Tests

```powershell
.\gradlew.bat :services:tenant-service:spotlessApply :services:tenant-service:build
.\gradlew.bat :services:tenant-service:integrationTest
```

`build` runs the unit, component and architecture tests without Docker. `integrationTest` needs
Docker: PostgreSQL with the restricted roles (including that one institution cannot see another and
that history cannot be changed) and a real Valkey for the keys of the authorizer contract.

## Not built yet

- Routes of modules and their rules: MPC-655, MPC-153 and MPC-157. The contract only lists what is
  implemented; the catalogue of modules in `ModuleCatalogue` comes from the demo of the web
  application and still has to be confirmed against RN-107 of DOC-REQ-04.
- Suspension, reactivation and its events (HU-TEN-006): `status` is always `ACTIVE` today.
- Parameters and periods (HU-TEN-003, HU-TEN-005), and the events of the institution through the
  outbox (`InstitucionCreada`, `ModuloActivado`).
- HU-TEN-001, whose scope for a single-institution installation is open in MPC-707.
- Deployment in QA and the gateway routes (MPC-706).
