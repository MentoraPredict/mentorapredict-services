# Authorization state contract v1

Status: the keys and the token checks were approved by the identity-service owner on 2026-12-03 (MPC-549). Until 2026-12-23 an API Gateway Lambda authorizer applied them; now each service applies them itself, with the filter of [`libs/platform`](../../platform/src/main/java/ec/edu/mentora/platform/authorization). The Lambda was removed because the laboratory allows 10 concurrent Lambda executions and the accounts were deactivated after a load test. Not deployed yet. It assumes that `identity-service` issues the tokens (ADR-0038, still proposed) and replaces the revocation lookup of ADR-0037, which only names session identifiers.

API Gateway passes the `Authorization` header through and checks nothing. A service first validates the signature, issuer and expiry of the token, then the filter applies the checks of this contract, and then the service applies roles and permissions. `identity-service`, `tenant-service`, `audit-service`, `classroom-service` and `people-service` apply it. `attendance-service` and `academic-service` do not: they only serve gRPC inside the network and the gateway does not publish them.

Each installation serves a single institution, whose identifier `identity-service` generates (MPC-660). The institution of a request is the `tid` of its token; the gateway removes any `X-Tenant-Id` sent by the client.

## Trusted issuers

Each service is configured with the issuers it trusts and the address of their keys, as before. `identity-service` is one; Keycloak only while its users still receive Keycloak tokens.

## Token checks

On every route that asks for a token, a request is accepted only if all of these hold:

1. The header is `Authorization: Bearer <token>`.
2. The algorithm is `RS256`, the token names a `kid`, and the service verifies the signature with the key of the issuer named in `iss`.
3. `aud` contains `mentora-api` (`mentora.authorization-state.audience`).
4. `exp` and `iat` are present, the token is within its validity period with at most 60 seconds of clock difference, and `exp - iat` does not exceed 300 seconds (`mentora.authorization-state.max-token-lifetime-seconds`).
5. The claims required by [access-token-v1](access-token-v1.schema.json) are present: `jti`, `sub`, `sid`, `roles`, `azp`, `idp`.
6. `tid` is present and `tid` and `sub` are lower case UUIDs. `sid` has 1 to 128 characters out of `A-Z a-z 0-9 . _ -`.

Decisions are never cached: each request reads the state.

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

## Volume limit

There is no usage plan or API key. API Gateway limits the rate and the burst of each method of the stage (`throttle` of `70-edge`), which is not a limit for the installation as a whole and also covers the public routes and the web.

## Result

| Case | Response |
| --- | --- |
| Token missing, malformed, or failing a token check | 401 |
| Revoked user or session | 401 |
| `tid` is not the identifier of the installation | 403 |
| Institution missing or not `ACTIVE` | 403 |
| Valkey does not answer, `revocations:ready` or `installation` is missing, or the keys of the issuer cannot be obtained | 503 |

The body is `{"message":"Unauthorized"}`, `"Forbidden"` or `"Service unavailable"`, and a 401 carries `WWW-Authenticate`. Logs carry the reason of a rejection, `tid`, `kid` and `jti`. They never carry tokens or personal data.

## Public routes

Only these are served without the checks: `GET /v1/login-methods`, `GET /oauth2/jwks`, `POST /v1/emergency-sessions`, `POST /v1/sessions`, `POST /v1/sessions/renewal`, `POST /v1/sessions/closure`, `GET /v1/redirect-sign-ins`, `GET /v1/redirect-sign-ins/callback` and `POST /v1/redirect-sign-ins/sessions`. `identity-service` also serves the two emergency activation routes without a token, inside the network only: the gateway answers them with 404. The gateway sets no limit of its own on the sign-in routes beyond the stage throttle: `identity-service` limits refused attempts.

## Configuration of a service

`mentora.authorization-state.valkey-url` is the address of the Valkey, with its password, so pass it as a secret; the service needs network access to it. `mentora.authorization-state.enabled` is `true` unless a local or test profile turns it off; turned off, the service logs a warning and checks nothing of this contract.

## Known limits

- If `identity-service` cannot write a revocation while Valkey keeps answering, the services accept the revoked token until the write succeeds or the token expires (at most 300 seconds).
- The filter does not check scopes or require a recent sign-in for sensitive routes, although DOC-ARQ-07 section 7.1 asks the gateway layer for both. The token contract does not define scopes yet.
- A request with no valid token reaches a service before it is refused.
- A service that is down or slow to reach Valkey answers 503 to every request with a token.

## Pending outside this contract

- Ratification of ADR-0038 and the matching change to ADR-0037.
- Suspending and reactivating an institution (HU-TEN-006, MPC-173): today its state is written as it is kept, and nothing changes it.
