# identity-service

The module A identity service will orchestrate institutional access methods,
roles and identity policies. Keycloak is responsible for authentication and
issuing tokens. At runtime the service still exposes only operational health
endpoints: it has no business API and no login. It already validates access
tokens and denies every route without a rule (see
[Access control](#access-control)). The account-linking rule and its adapters
exist and are tested, but are not wired yet (see below).

## Run locally

Requirements: JDK 21 and a running Docker Desktop. From the repository root:

```powershell
docker compose up -d identity-postgres
.\gradlew.bat :services:identity-service:bootRun --args="--spring.profiles.active=dev"
```

In another terminal, check `http://localhost:8080/actuator/health` and the
`/actuator/health/liveness` and `/actuator/health/readiness` probes. The base
requires PostgreSQL but not a broker. The local database uses a separate volume
from the existing development PostgreSQL and from Keycloak. Its host port is
`5433` by default; set `IDENTITY_DB_PORT` in `.env` to change it.

Flyway connects as `idn_migrator` and prepares the `idn` schema; the application
connects as `idn_app` and cannot create schema objects or bypass row security.
The account-person link table is scoped by institution with row-level security.
The local passwords are only for development.
QA and production must supply `DB_URL`, `DB_USER`, `DB_PASSWORD`,
`DB_MIGRATION_USER` and `DB_MIGRATION_PASSWORD` through their environment;
`DB_MIGRATION_URL` is optional. Do not commit real credentials.
The migration grants access to the PostgreSQL role `idn_app`, which must exist
before Flyway runs. The migration role must be allowed to create the `idn`
schema. Database and role provisioning outside local development is separate.

## Build and run with Docker Compose

From the repository root, with Docker running:

```powershell
docker compose up -d --build identity-service
Invoke-RestMethod http://localhost:8081/actuator/health
docker compose logs identity-service
docker compose stop identity-service
```

The service is exposed on port `8081` by default; set `IDENTITY_PORT` in the
local `.env` file to use another host port. Compose waits for the dedicated
PostgreSQL container; Kafka is not required. The Dockerfile builds from the repository root because the Gradle
wrapper, convention plugins and shared libraries live there. It runs the
application as a non-root user.

## Tests and contracts

```powershell
.\gradlew.bat :services:identity-service:build
.\gradlew.bat :services:identity-service:integrationTest
```

The integration tests need Docker. They start throwaway PostgreSQL and Keycloak
containers; Keycloak uses the same image as `compose.yml` and imports
`infra/local/keycloak/mentora-realm.json`, so they need neither your `.env` nor the
local Keycloak. Starting Keycloak adds a few minutes.

The shared identity contracts are indexed in [libs/contracts](../../libs/contracts/README.md).
The service does not implement them yet. Federated login, identity policies and
deployment to AWS are covered by separate tasks.

MPC-87 adds an isolated account-linking rule that requires a confirmed person
in the institution and a confirmed Keycloak account before attempting an atomic
link. A PostgreSQL adapter and tenant-scoped table are prepared, but the rule is
not wired to a runtime API. The people projection, authorization and invitation
delivery remain to be implemented and verified. The service does not create
Keycloak users or send invitations. The PostgreSQL adapter joins the caller's
transaction; atomic publication through an outbox still needs implementation
and verification. The shared `JdbcOutboxStore` obtains its own JDBC connection,
so its participation in this transaction must be addressed and tested before
using it for atomic account events. Each institution manages its own account
links, roles and access methods. Uniqueness is enforced within the institution;
there is no automatic cross-institution identity linking. A shared principal
identity may be designed later, with explicit, secure verification.

The use case exposes an input port under `application.port.in`; the person,
account and repository dependencies are separate output ports under
`application.port.out`. `AccountLink` is an immutable Java record: its accessors
read the identifiers and no setter can mutate a validated link. No production
event is emitted yet; define its contract and transactional outbox with the
account and invitation workflow before enabling publication.

### Keycloak account lookup

`KeycloakAccountLookup` (`infrastructure.keycloak`) confirms that an account
belongs to an institution. It signs in as the `identity-service` client with
client credentials and reads the user through the Admin API.

- It confirms the account only if its `tid` attribute has exactly one value and it
  is the institution. This is provisional: choosing between several institutions
  is not designed yet.
- It answers "not confirmed" for an account of another institution, without `tid`
  or that does not exist.
- It throws an exception, so nothing is linked, when Keycloak rejects the client,
  fails, redirects, answers something else or cannot be reached. It waits at most
  2 seconds to connect and 5 seconds for each answer. It does not retry.
- It does not check whether the account is enabled.

It is **not wired yet**: the service reads no Keycloak settings and starts without
Keycloak. `KeycloakSettings` receives the URL, realm, client and secret. When the
rule is wired, they must come from the environment; never commit the secret.

## Access control

The service is a stateless OAuth 2 resource server (`interfaces.security`). It
follows the proposed [token contract](../../libs/contracts/identity-tenant-proposal.md).

A bearer access token is accepted only with a valid RS256 signature, the
configured issuer, `mentora-api` in `aud`, a `sub` and an `exp` that has not
passed (with Spring's default tolerance of 60 seconds).

| Route | Rule |
| --- | --- |
| `/actuator/health`, its probes and `/actuator/info` | Open |
| `/v3/api-docs` and Swagger UI | Open; served only with the `dev` profile |
| `POST /v1/accounts` | Role `ADM`. **The route does not exist yet**; the rule is provisional |
| Anything else | Denied |

Without valid credentials a protected route answers `401`; with a valid token that
is not allowed, `403`.

- The institution comes only from the `tid` claim of the validated token, which
  must be a single UUID. Headers and parameters such as `X-Tenant-Id` are
  ignored. It is set in `TenantContext` for the request and cleared afterwards.
- Institution roles count only together with a valid `tid`. Platform roles
  (`PLT_*`) grant nothing in this service.
- A token stays valid until it expires: revoked sessions are not detected here.

| Variable | Meaning |
| --- | --- |
| `IDN_TOKEN_ISSUER` | Expected issuer, for example `https://<keycloak>/realms/mentora`. When it is empty, as in QA and prod today, the service starts and rejects every token |
| `IDN_TOKEN_JWKS_URI` | Optional address of the public keys. By default, `<issuer>/protocol/openid-connect/certs` |

The `dev` profile and `compose.yml` point to the local Keycloak. It does not need
to be running for the service to start: the keys are read when the first token
arrives.

## Local Swagger UI

With the `dev` profile, open `http://localhost:8081/swagger-ui.html` when using
Compose, or `http://localhost:8080/swagger-ui.html` when running Gradle locally.
The generated OpenAPI document is available at `/v3/api-docs` and currently
describes operational Actuator routes only; the service has no business API yet.
The UI and generated documents are disabled by default, including QA and prod.
The module A public REST contract belongs to the `tenant-service` facade; this
local operational documentation is not that public contract.
