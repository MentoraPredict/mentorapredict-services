# identity-service

The module A identity service will orchestrate institutional access methods,
roles and identity policies. Keycloak is responsible for authentication and
issuing tokens. The service exposes account creation to institutional
administrators, validates access tokens and denies routes without a rule (see
[Access control](#access-control)).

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
Federated login, identity policies and deployment to AWS are covered by separate tasks.

MPC-87 provides an account creation API that requires a confirmed person in the
local people projection. Identity creates or recovers a Keycloak account and
stores the link, user-created event and invitation request in one database
transaction. The producer of the proposed people event is still to be implemented
by the people module. The invitation request is published asynchronously; its
consumer, activation link and delivery confirmation are pending the n8n
integration. Publishing to Kafka does not confirm email delivery.

Set `IDN_EVENTS_ENABLED=true`, `IDN_INSTITUTION_ID` and
`IDN_KAFKA_BOOTSTRAP_SERVERS` to enable the people consumer and event relay for
the installation. Configure Keycloak through `IDN_KEYCLOAK_BASE_URL`,
`IDN_KEYCLOAK_REALM`, `IDN_KEYCLOAK_CLIENT_ID` and
`IDN_KEYCLOAK_CLIENT_SECRET`. The event format and replay requirements are in
[account-events-v1](../../libs/contracts/identity/account-events-v1.md).

The use case exposes an input port under `application.port.in`; the person,
account and repository dependencies are separate output ports under
`application.port.out`. `AccountLink` is an immutable Java record: its accessors
read the identifiers and no setter can mutate a validated link. Event delivery
is at least once and consumers must deduplicate by event ID.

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

This lookup adapter is separate from the provisioning flow. Keycloak settings
come from the environment; never commit the secret.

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
| `POST /v1/accounts` | Role `ADM` and an institution in the validated token |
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

## Signing keys

identity-service can sign its own access tokens (RS256, five minutes). It trusts
them alongside the Keycloak tokens, and publishes the public keys at
`/oauth2/jwks`. Today only the emergency sign-in issues a token to a person.

| Variable | Value |
| --- | --- |
| `IDN_ISSUER` | `iss` of the tokens identity-service signs. |
| `IDN_SIGNING_KEY_FILE` | RSA private key, PKCS#8 PEM, at least 2048 bits. |
| `IDN_PUBLISHED_KEY_FILES` | Optional, comma separated: other public keys (PEM) to publish. |

Set the first two together, or neither. Keys never go into the repository or the
database. To create a local one:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out identity-signing.pem
openssl pkey -in identity-signing.pem -pubout -out identity-signing.pub.pem
```

To rotate without rejecting valid tokens: add the public part of the new key to
`IDN_PUBLISHED_KEY_FILES` and restart; once the consumers have read it, make the
new key the signing one and move the old public key to the list; after the last
old token expires, remove it.

## Emergency administrators

Each institution can keep emergency administrators who sign in without Keycloak
or any other external method. They need a password of 14 to 128 characters and a
code of an authenticator application. Five failures in a row lock the account for
fifteen minutes, and every attempt is recorded. It does not help when
identity-service or its database is down.

| Variable | Value |
| --- | --- |
| `IDN_EMERGENCY_KEY_FILE` | File with a base64 key of 32 bytes that encrypts the second factors. |
| `IDN_EMERGENCY_BOOTSTRAP_INSTITUTION` | Institution whose first emergency account may be created. |
| `IDN_EMERGENCY_BOOTSTRAP_SECRET` | Random secret of at least 32 characters for that creation. |

Signing keys (above) are needed too. To create the secrets locally:

```bash
openssl rand -base64 32 > identity-emergency.key
openssl rand -base64 48
```

To create the first account: `POST /v1/institutions/{id}/emergency-activations`
with the username, the bootstrap secret and a new password; add the returned
secret to an authenticator application; confirm with a code at
`.../emergency-activations/confirmation`. Then remove the bootstrap variables.
Sign in at `/v1/institutions/{id}/emergency-sessions`.

## Local Swagger UI

With the `dev` profile, open `http://localhost:8081/swagger-ui.html` when using
Compose, or `http://localhost:8080/swagger-ui.html` when running Gradle locally.
The generated OpenAPI document is available at `/v3/api-docs` and includes the
account creation route.
The UI and generated documents are disabled by default, including QA and prod.
The module A public REST contract belongs to the `tenant-service` facade; this
local operational documentation is not that public contract.
