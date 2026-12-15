# API Gateway authorizer contract v1

Status: approved by the identity-service owner on 2026-12-03 (MPC-549). [`services/api-authorizer`](../../../services/api-authorizer/README.md) implements it and `identity-service` writes its keys; neither is deployed yet. It assumes that `identity-service` issues the tokens (ADR-0038, still proposed) and replaces the revocation lookup of ADR-0037, which only names session identifiers.

The authorizer is the Lambda TOKEN authorizer of the REST API. For each request that carries a token it decides whether the request reaches a service. Services validate the token again and apply roles and permissions themselves.

Each installation serves a single institution, whose identifier `identity-service` generates (MPC-660).

## Trusted issuers

The authorizer reads a list of trusted issuers from its configuration. Each entry has the exact `iss` value, the address of its key set, the expected audience and the longest accepted token lifetime.

| Issuer | When it is listed | Key set |
| --- | --- | --- |
| `identity-service` | Always | `/oauth2/jwks` |
| Keycloak | Only while the installation has Keycloak enabled and its users still receive Keycloak tokens | `/realms/<realm>/protocol/openid-connect/certs` |

Removing Keycloak is a configuration change. Once Keycloak is only a sign-in method of `identity-service` (MPC-613), its entry is removed and the authorizer sees `identity-service` tokens only. The entry is listed by configuration only: the authorizer does not read the access methods that the institution enables.

## Token checks

A request is accepted only if all of these hold:

1. The header is `Authorization: Bearer <token>`.
2. The algorithm is `RS256`, the token names a `kid`, and the signature verifies with that key of the issuer named in `iss`. The `iss` claim only selects the entry.
3. `aud` contains the audience of the entry (`mentora-api`).
4. `exp` and `iat` are present, the token is within its validity period with at most 60 seconds of clock difference, and `exp - iat` does not exceed 300 seconds.
5. The claims required by [access-token-v1](access-token-v1.schema.json) are present: `jti`, `sub`, `sid`, `roles`, `azp`, `idp`.
6. `tid` is present and `tid` and `sub` are lower case UUIDs. `sid` has 1 to 128 characters out of `A-Z a-z 0-9 . _ -`.

Public keys may be cached for up to 10 minutes. An unknown `kid` triggers a new download, at most once every 30 seconds per issuer. Authorization decisions are never cached: the authorizer result TTL stays at 0.

## State in Valkey

All keys start with `mp:authz:v1:`. A change of format uses a new version prefix.

| Key | Value | Writer | Expiry | If the key is missing |
| --- | --- | --- | --- | --- |
| `revocations:ready` | `1` | `identity-service` | None | Reject every request |
| `installation` | Identifier of the institution of the installation, lower case UUID | `identity-service` | None | Reject every request |
| `revoked:user:<tid>:<sub>` | Whole epoch seconds of `revokedBefore` | `identity-service` | 600 s after `revokedBefore` | The user has no revocation |
| `revoked:session:<tid>:<sid>` | `1` | `identity-service` | 600 s after the session ends | The session is open |
| `institution:<tid>` | `ACTIVE` or `SUSPENDED` | `tenant-service` | None | Reject |

Rules:

- A token is accepted only if its `tid` is the value of `installation`. A value that is not a lower case UUID counts as missing.
- `identity-service` writes `installation`, the revoked users and ended sessions of the last 600 seconds and `revocations:ready` together, in one script, every second and from its start. A value of `installation` is replaced; a later `revoked:user` is kept.
- A session ends when its user closes it, changes their password, sends a renewal token twice, or has all their sessions revoked. Only sessions identity-service keeps are written: those of a sign-in with user name and password.
- A token is revoked when `iat <= revoked:user`. This is the rule `identity-service` already applies.
- A writer never replaces `revoked:user` with an earlier moment.
- The expiry of 600 seconds covers the 300 seconds of token lifetime and the clock difference. A longer token lifetime requires a longer expiry first.
- Only the exact value `ACTIVE` allows an institution. A value that cannot be read as described rejects the request.
- `identity-service` keeps PostgreSQL as the source of truth. Writing the whole state each time retries a failed write and fills a Valkey that lost its data. When it cannot read the revocations, it writes nothing.
- Valkey must not evict these keys (`maxmemory-policy noeviction`).
- `tenant-service` installs the institution that `installation` names and writes `institution:<tid>` again every few seconds, which fills a Valkey that lost its data.

## Usage plan

The installation has one usage plan. The authorizer reads its API key from its configuration, not from Valkey. The key is never committed to the repository. Without it the authorizer rejects every request.

## Result

| Case | Response |
| --- | --- |
| Token missing, malformed, or failing a token check | 401 |
| Revoked user or session | 401 |
| `tid` is not the identifier of the installation | 403 |
| Institution missing or not `ACTIVE` | 403 |
| Valkey does not answer, `revocations:ready` or `installation` is missing, the usage key is not configured, or the keys of the issuer cannot be obtained | 503 |

To answer 503 the gateway has to override the status of its authorizer failure response (**verify** the response type when building the integration).

An accepted request returns:

- `principalId`: the `sub` claim;
- an `Allow` policy for the invoked method;
- `context.tenantId`: the validated `tid`, and nothing else;
- `usageIdentifierKey`: the configured API key. It selects a usage plan and does not authenticate anyone.

The gateway sets `X-Tenant-Id` from `context.tenantId`, replacing any value sent by the client.

Logs carry the reason of a rejection, `tid`, `kid` and `jti`. They never carry tokens, usage keys or personal data.

## Known limits

- If `identity-service` cannot write a revocation while Valkey keeps answering, the gateway accepts the revoked token until the write succeeds or the token expires (at most 300 seconds).
- The authorizer does not check scopes or require a recent sign-in for sensitive routes, although DOC-ARQ-07 section 7.1 asks the gateway layer for both. The token contract does not define scopes yet.
- Routes that are called without a token cannot pass through this authorizer. The gateway publishes `GET /v1/login-methods`, `GET /oauth2/jwks`, `POST /v1/emergency-sessions`, `POST /v1/sessions`, `POST /v1/sessions/renewal`, `POST /v1/sessions/closure`, `GET /v1/redirect-sign-ins`, `GET /v1/redirect-sign-ins/callback` and `POST /v1/redirect-sign-ins/sessions` without it. The two emergency activation routes are not published: the first account is created from inside the network. The gateway sets no limit of its own on the sign-in routes: identity-service limits refused attempts, and nothing limits their volume yet.

## Pending outside this contract

- Ratification of ADR-0038 and the matching change to ADR-0037.
- Suspending and reactivating an institution (HU-TEN-006, MPC-173): today its state is written as it is kept, and nothing changes it.
