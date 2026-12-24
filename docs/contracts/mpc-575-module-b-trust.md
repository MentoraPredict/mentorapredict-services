# MPC-575: Module B trust and tenant context

> Integration review against `origin/dev` `2330a3a79ca403d80a9bd9a48f0cf7f71464c1a1`:
> the historical baseline and tests below predate the merge. Identity now writes
> session revocations for sessions it manages, per `authorizer-contract.md` (now `authorization-state-contract.md`; the Lambda was removed on 2026-12-23) and
> `AuthorizerStateConfiguration`; that is not a deployed-path verification. The
> institution-state writer remains pending. Identity's sign-in, issuer and
> Keycloak client configuration changed; PEO still configures one JWT issuer,
> and its required-claims list does not explicitly include `exp`. Review both
> issuers and security ownership before relying on the integrated path. ADR-0038
> remains proposed, not approved. Identity refactored token issuance under
> `TokenIssuingConfiguration`; the class paths below describe the earlier tree.
> See MPC-578 for integrated validation.

Inspected baseline: `ff35b2a42566bf7cf59a7e0e16aee832edf5df98`. Local evidence
is not approval by external contract owners. The coordinator states ADR-0037 is
accepted and ADR-0038 is proposed. The authorizer contract v1 records identity
owner approval but explicitly assumes ADR-0038 and proposes a change to ADR-0037;
this does not establish its deployment or architectural ratification.

| Component | Identity and validation | Roles and tenant | Status and discrepancy |
| --- | --- | --- | --- |
| PEO REST | One configured issuer and JWKS; Spring Nimbus checks signature, issuer, timestamps and audience. `jti`, `sub`, `sid`, `roles`, `azp`, `idp`, `tid`, `iat` must be present. Local default: Keycloak. | Business routes require ADM, AUT or SEC. Tenant comes from authenticated JWT `tid` parsed as UUID. Client headers and parameters do not establish it. | Implemented locally. Claim presence does not validate all types or semantics. `exp` is not explicitly required and Spring's default timestamp validator accepts absent expiry. No local revocation or institution-state lookup. |
| ACA | No authenticated business transport adapter exists. Candidate proto does not establish caller identity. | Application ports require `TenantContext`; no production request boundary currently establishes it from a verified caller. | Pending. Do not trust client tenant metadata without agreed authentication and authorization. |
| Identity | External issuer decoder and optionally own-issuer decoder check signature, issuer, audience, expiry and subject. Own RS256 tokens last five minutes and include `jti`, `sub`, `sid`, `tid`, `roles`, `azp`, `idp`, `iat`, `exp`, `amr`. | Route rules and institutional roles; tenant filter and revocation filter. | Implemented code is not evidence of deployment or issuer migration. Keycloak remains a configured external issuer; own tokens currently include emergency sign-in. |
| API authorizer | Configured trusted issuers and HTTPS JWKS; RS256, `kid`, audience, required claim formats and maximum lifetime; 60-second clock tolerance. | Authenticated `tid`; checks installation, user/session revocation and institution status in Valkey. Business permissions remain the service's responsibility. | Code exists; deployment unverified. Identity's publisher is off by default. The contract identifies no session-revocation writer and no institution-state writer yet. A failed publication can leave stale revocation state while Valkey still answers. |
| Shared platform and database | `TenantContext` and `TenantScope` carry context; they do not authenticate its source. JDBC sets `app.tenant_id` transaction-locally and includes tenant in queries. | PostgreSQL forced RLS and tenant-scoped keys with restricted application roles. | Implemented. Isolation depends on transactions, role grants and trusted context. ACA default V1 grants legacy `svc_app`, not independent `aca_app`. |

PEO `PersonasApiTest` checks no bearer, malformed token, missing/invalid tenant
and insufficient role. `TenantContextFilterTest` checks per-request scope,
exception cleanup, unauthenticated context and spoofed client tenant values.
`PersonasApiIT` checks cross-tenant reads with PostgreSQL RLS and spoofed header
and parameter. These API and filter tests inject mock JWT authentication.
`JwtPeoConfigTest` separately exercises the configured decoder with ephemeral
RSA keys and a loopback JWKS: a valid signed token is accepted; wrong signature,
issuer, audience and an expiry more than 60 seconds in the past are rejected.
It does not test an actual Keycloak deployment or Gateway. ACA `AislamientoRlsIT` and
`RelacionesTenantIT` exercise database isolation with synthetic tenants, not
a gRPC boundary. The authorizer has separate signature, token-rule and state
tests. None establishes live Gateway/Valkey/Identity/PEO integration.

## Decisions and ownership

- **Identity / Module A:** agree issuers and transition, JWKS rotation, claim
  types and mandatory expiry, Keycloak mapping, institutional identity, role
  catalog and permissions, revocation and rejection behavior. Do not change
  the issuer based on ADR-0038 while it is proposed.
- **Identity and platform:** reconcile ADR-0037 and the v1 contract's ADR-0038
  assumptions; confirm deployment, gateway header overwrite, direct-service
  access controls, Valkey ownership, session and institution writers, state
  freshness and failure policy.
- **Platform and Module B:** agree gRPC service identity, authentication,
  transport security in ECS, audience, delegation, trusted tenant propagation,
  authorization, revocation, deadlines, error mapping and cleanup. The candidate
  `libs/contracts/proto/academic-service/v1` implements none of these.
- **Module B:** preserve tenant context and RLS. MPC-495 owns the PEO business
  adapter and MPC-499 the ACA business adapter, subject to agreed interfaces and
  security. MPC-575 records cross-cutting evidence; it does not implement those
  adapters or MPC-576/577/578.

## Local validation

PEO `build` passed with 44 unit/architecture tests, 0 failures and 0 skipped;
the architecture gate passed and domain line coverage was 93.44% (57/61).
Selected PEO PostgreSQL integration suites passed 4 tests. Selected ACA RLS
suites passed 2 tests and selected authorizer suites passed 43 tests; their
Gradle tasks were up-to-date from the preceding execution. All counts are for
this local workspace, using synthetic data.

MPC-495 must address PEO's missing `exp` enforcement and add a negative test
for a signed JWT without `exp`, after coordinating the agreed token contract.
Before QA, test other missing claims, key rotation and the deployed path end to
end. Resolve direct-access revocation with owners; local tests do not prove
deployment.

## Module A artifacts inspected

- `infra/local/keycloak/mentora-realm.json` configures Keycloak 26.8.2 (image
  pinned in `compose.yml`), RS256 and a 300-second access token. `mentora-web`
  and `mentora-mobile` use authorization code with PKCE S256; direct password
  grant is disabled. Their mappers put `mentora-api` in `aud`, realm roles in
  `roles`, the user attribute `tid` in the token, and `idp=propio`. Keycloak
  discovery is `/realms/mentora/.well-known/openid-configuration`; authorization,
  token and keys are `/realms/mentora/protocol/openid-connect/auth`, `/token`
  and `/certs` respectively. The latter two share the same protocol path.
  Refresh-token rotation is configured (`revokeRefreshToken`, maximum reuse 0).
- `identity-service` configures external issuer/JWKS in
  `interfaces/security/ExternalTokenDecoder.java` and `application.yml`.
  `NimbusAccessTokenIssuer` and `AccessTokenParameters` implement an alternative
  own RS256 token; `EmergencySessionController` exposes
  `POST /v1/emergency-sessions` for an enrolled emergency administrator and
  `SigningKeyController` exposes `GET /oauth2/jwks`. Own issuer and keys must be
  configured. This implementation does not settle the proposed ADR-0038.
- `libs/contracts/identity/access-token-v1.schema.json` is a **proposal**:
  required `iss`, `aud`, `exp`, `iat`, `jti`, `sub`, `sid`, `roles`, `azp`,
  `idp`; optional `tid`, `org`, `acr`, `amr`. PEO and the authorizer additionally
  require `tid`. The authorizer requires lowercase canonical UUIDs for `sub` and
  `tid`; Identity's `RequestRevocation` parses `sub` as UUID. `tid` is the
  authenticated institution, not a person or a role. Account event documentation
  equates Keycloak `sub` with Identity account ID only for Keycloak accounts.
- `libs/contracts/openapi/identity-service.yaml` covers account provisioning,
  roles, permissions, access providers, login methods, revocation, emergency
  sessions and JWKS. `libs/contracts/avro/mp.a.usuario.v1.avdl` and
  `libs/contracts/identity/account-events-v1.md` describe account, invitation
  and revocation events; the wire contract specifies JSON CloudEvents, not Avro
  encoding. The PEO registration snapshot required by Identity is not produced.
  No Identity gRPC contract or implementation was found in the inspected paths.
- Identity revokes tokens issued at or before the user's `revokedBefore` and
  attempts Keycloak session logout (`RequestRevocation`, session use case and
  Keycloak adapter). `authorizer-contract.md` defines Valkey checks; its state
  publisher is opt-in and the documented session and institution writers remain
  absent. PEO has no independent revocation consumer. The Identity README's old
  statement that revoked sessions are not detected conflicts with the newer
  filter implementation; use the code and test the deployed configuration.
- Shared `libs/platform/.../tenant/TenantContext.java` and `TenantScope.java`
  carry tenant context only; they are not JWT validators. No common reusable
  JWT security implementation was found under `libs`.

## Producer to PEO

| Producer artifact | PEO expectation and compatibility | Evidence / adaptation |
| --- | --- | --- |
| Keycloak realm issuer and public JWKS | One exact issuer and reachable JWKS; compatible when `OIDC_ISSUER_URI` is the actual `iss` and `OIDC_JWK_SET_URI` is reachable from PEO. | `JwtPeoConfig`; `compose.modulo-b.peo.yml`. Issuer and network JWKS URL can differ. |
| Keycloak `aud=mentora-api`, `roles` list and mapped `tid` | PEO accepts audience and requires `roles`, `tid`; business access needs ADM/AUT/SEC and UUID `tid`. | Realm mappers and PEO security/filter. Local Keycloak-issued tokens passed the PEO checks below. |
| JWT `exp` issued by Keycloak or Identity | Compatible for normal issued tokens; PEO rejects sufficiently expired tokens but does not explicitly require `exp`. | `JwtPeoClaims.required`, default timestamp validation; Identity `AccessTokenValidators` explicitly requires expiry. PEO should enforce presence after coordination and add negative tests. |
| Identity own issuer and JWKS | Technically configurable as PEO's one issuer and JWKS, with compatible claim names. | `AccessTokenParameters`; not evidence of a migration decision or simultaneous multi-issuer support in PEO. |
| User/session revocation and institution state | Gateway contract can enforce both; PEO alone does not. | Validate deployed gateway routing and direct-access controls; agree failure and freshness policy before deciding any local enforcement. |
| Custom role / permissions catalogue | PEO authorizes fixed roles, not custom permission resolution. | `permissions-v1.md` is a proposal and says custom permissions do not yet grant access. |

For a local PEO connection set `OIDC_ISSUER_URI` to the exact issuer, reachable
`OIDC_JWK_SET_URI` to that issuer's public keys and `MENTORA_API_AUDIENCE` to
`mentora-api`; provide PEO's independent PostgreSQL database and migration/app
roles. Keycloak needs its own PostgreSQL and bootstrap credentials. Kafka is
needed for event relay, not for JWT verification; Valkey and Identity are not
needed for a direct PEO-to-Keycloak token test. A direct test does not exercise
Gateway or revocation. Compose's shared Kafka needs the documented internal
listener for container clients.

## Real local Keycloak-to-PEO evidence

On the inspected baseline, the local authentication test imports the official realm
in a uniquely named Compose project with independent Keycloak and PEO PostgreSQL
volumes. It creates synthetic ADM users in two tenants and an EST user, signs
them in with authorization code and PKCE, and starts the PEO boot jar against
the isolated database and the real Keycloak JWKS. PEO's event relay is disabled
for this authentication-only test; this is not an event-integration test.

The final execution completed successfully: three actual Keycloak access tokens
were obtained. PEO returned 201 for creation and 200 for the owner's read, 403
for EST, 404 for the other tenant's read, and 401 for a modified signature. It
also rejected an actual expired Keycloak token with 401 after waiting beyond the
60-second clock tolerance. Only in this throwaway realm the token lifetime was
reduced to one second for that case; the retained test realm keeps this setting.
Earlier attempts reproduced the other HTTP results but exited nonzero because of
Windows log cleanup and a rejected realm-restore request, respectively.

Run from the repository root with `python infra/local/modulo-b/test_keycloak_peo.py`
after `./gradlew :services:people-service:bootJar` and obtaining the pinned
Keycloak and PostgreSQL Compose images. The script uses the PEO boot jar present
in the workspace, so rebuild it from the intended revision first. The script starts and
stops a uniquely named project and retains its synthetic containers, volumes
and network. It does not demonstrate Gateway, Identity, Valkey, refresh,
revocation, Kafka or production integration. No pre-existing resource was
removed. The signed-token tests do not establish the response to a JWT missing
`exp`; explicit enforcement remains a separate PEO gap.
