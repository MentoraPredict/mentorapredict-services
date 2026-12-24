# Who evaluates permissions — decision for MPC-718

Status: **option 1 chosen by the identity-service owner on 2026-12-12; pending review by a second person** (a condition of MPC-718). The matrix and the catalogue (MPC-721), `GET /v1/me/permissions` (MPC-722) and the event (MPC-723) are implemented in `identity-service`; no service evaluates them yet (MPC-724). The permissions themselves are in [base-role-permissions-v1.md](base-role-permissions-v1.md).

## Context

The services authorize by the role of the token (`hasRole("ADM")` in `identity-service`, `actor.hasRole(...)` in `attendance-service`). The permission catalogue exists and custom roles (`CUSTOM:<uuid>`) can be created and assigned, but **no service evaluates permissions**: a custom role grants nothing ([roles-v1.md](roles-v1.md)). `audit-service` (MPC-708) needs `ADM` on its read routes only until this exists, although MPC-714 speaks of the permission `aud.log.read`.

Also, no base role has a list of permissions yet; [base-role-permissions-v1.md](base-role-permissions-v1.md) proposes it.

## Options

| | 1. identity-service evaluates and the services ask | 2. A new authorization service | 3. The token carries the permissions |
| --- | --- | --- | --- |
| What changes | One endpoint and one event in `identity-service`; one library in `libs/platform` | A thirteenth service of module A: card in DOC-ARQ-04, database, ECS service, gateway routes, Terraform, QA and production deployment | The token issuer and every service |
| Roles and sessions | Same database and same transaction: taking a role already revokes the sessions | Two databases: taking a role and revoking sessions can no longer be one step | Same as 1 |
| Decision already taken | Fits ADR-0038: "roles and permissions live only in `identity-service`" | Reopens it | Fits |
| Latency | One call per user, cached 60 seconds | One call per user, plus one more service that can fail | None |
| Size of the token | Unchanged | Unchanged | Grows with roles, direct grants and scopes. A change of role is not seen until the token expires, unless sessions are revoked |
| Failure | The service denies if identity does not answer and the cache expired | Same, with one more point of failure | None, but the token can be stale for up to five minutes |
| Cost for the project | Low | High: scope was limited to `tenant-service` and `identity-service` | Medium |
| Fits the scopes (`c`, `t`, `h`) | Yes: the scope is named, the service resolves it | Same | Same |

## Decision

**Option 1.** `identity-service` stays the owner of roles, catalogue, direct grants and denials, and computes the effective permissions of a user. The token does not change: it keeps carrying role codes. Each service asks for the effective permissions through a shared library and applies the scopes with its own data.

Reasons: it keeps roles and sessions in one transaction; it does not add a service or a point of failure to the sign-in path; it keeps the token small; and a central service could not decide scopes such as "the classes of this teacher", which only the services know.

## How it works

1. **Token.** `roles` keeps the base codes and `CUSTOM:<uuid>`. Nothing is added.
2. **Query.** `GET /v1/me/permissions` on `identity-service`. The service sends the same bearer token that the user sent; identity reads `tid` and `sub` from it, checks the revocations as it does for every route, and answers for that user only. No service credentials are needed and no user can ask for another.

```json
{
  "version": "7f3c0a",
  "grants": [
    { "permission": "grd.grade.read", "scopes": ["c", "t"] },
    { "permission": "grd.grade.update", "scopes": ["c"] }
  ],
  "denials": [
    { "permission": "grd.grade.create", "scopes": ["c"] }
  ]
}
```

   The answer already has the denials applied to the grants: `denials` is informative, for audit and screens. `version` is a hash of the content.

   As implemented (MPC-722): the roles are the ones `identity-service` keeps for (`tid`, `sub`), not the `roles` claim; for a token of Keycloak, whose `sub` is the account, the user is the one that account is linked to today, and an unlinked account only has the baseline; the baseline of section 3.1 of the matrix is always included; an emergency administrator, who is not a user, gets the grants of `ADM`; and the direct permissions and denials of the user are applied (MPC-147). Rules 8 (confidentiality agreement) and 9 (modules switched off) of the matrix are not applied yet, because `identity-service` does not have that data.
3. **Library.** `PermissionEvaluator` in `libs/platform`: `allows(permission)`, `scopesOf(permission)` and a Spring Security expression `@permissions.has('aud.log.read')`. It keeps the answer 60 seconds per `(tid, sub)`, with a bounded size.
4. **Event.** `EVT-IDN-PermisosModificados` on the existing topic `mp.a.usuario.v1`, with the user or the role concerned. A service that listens evicts its cache at once. A service that does not listen sees the change within 60 seconds.
5. **Scopes.** The library returns the scope letters; the service turns them into records: `c` through its teaching assignments, `t` through the tutor assignment, `h` through the links of people-service, `p` through the `sub`, `i` with the `tid`.

## Change, revocation and failure

| Case | What happens |
| --- | --- |
| A role or a grant is added | Seen at once by services that listen to the event, otherwise within 60 seconds |
| A role is taken | The sessions of the user are revoked, as today (MPC-103): the gateway rejects the token at once |
| A direct grant is removed or a denial is added | Same as taking a role: sessions revoked, event published |
| A denial is removed | It only gives access: event published, no revocation |
| A custom role of another institution | Not in the answer: grants are only computed for the `tid` of the token, and the role must belong to it and be active |
| Explicit denial | Wins over every grant, as in RN-335. Denial of a permission without scope removes all its scopes |
| `identity-service` does not answer | The cache is used until it expires; after that **the service denies** |
| The evaluator answers something unreadable | Deny |
| A platform role (`PLT_*`) | Outside this evaluation; the token roles keep working as today |

## What does not change

- The authorization state filter of each service. It does not read permissions, only identity, revocation and the state of the institution ([authorization-state-contract.md](authorization-state-contract.md)).
- The token contract ([access-token-v1.schema.json](access-token-v1.schema.json)).
- The base roles and how they are assigned (out of scope of MPC-718).
- Services keep `hasRole` until the library exists. A service moves to the permission only after its resource is in the catalogue and the negative tests exist.

## Tasks that follow

| # | Task | Jira |
| --- | --- | --- |
| 1 | Catalogue v2 and the grants of the base roles in `identity-service` (code, migration, test that keeps the files and the code identical) | MPC-721 |
| 2 | Effective-permissions use case, `GET /v1/me/permissions` and its OpenAPI | MPC-722 |
| 3 | Direct permissions and denials (already existed) | MPC-147, subtasks MPC-272 and MPC-274 |
| 4 | The event `EVT-IDN-PermisosModificados` and its entry in the account events contract | MPC-723 |
| 5 | `PermissionEvaluator` in `libs/platform`, with a fake for tests of the services | MPC-724 |
| 6 | `audit-service` moves from `ADM` to `aud.log.read` (follow-up of MPC-714) | MPC-725 |
| 7 | Negative tests by role (already existed) | MPC-340 and MPC-130 |
| 8 | Tell modules B and C: codes to confirm and the library to adopt | MPC-726 |

Order: 1, then 2 and 3, then 4 and 5, then 6 and 7. Task 8 can start as soon as this decision is accepted.

## When `audit-service` moves to `aud.log.read`

After tasks 1, 2 and 5 (MPC-721, MPC-722 and MPC-724) are merged in `dev`. Estimate: two sprints after this decision is accepted. The date depends on when the work starts and has to be confirmed by the owner. Until then `ADM` is the only role on the read routes, which matches what `ADM` has in the matrix (`aud.log.read:i`), so the change does not remove access from anybody; it adds `AUT`.

## Open points

- Whether `identity-service` should also publish the effective permissions in Valkey for the services (not needed now; the authorization state does not hold permissions).
- Whether the 60 seconds are right. Lower costs more calls; higher delays a granted permission.
- The points of section 7 of [base-role-permissions-v1.md](base-role-permissions-v1.md).
