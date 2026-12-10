# MPC-578: Module B security evidence and handoff

Status: **partial delivery** for owner review, not security acceptance or a QA
readiness assessment. Tested branch `fd11c4ab441373782dfedb460b6bd94d7b230596`
is based on `ff35b2a42566bf7cf59a7e0e16aee832edf5df98`. Its three commits are
`66f42a9` (MPC-575), `287ac38` (MPC-576), and `fd11c4a` (MPC-577).
The detailed test conditions are in [MPC-575](mpc-575-module-b-trust.md),
[MPC-576](mpc-576-sensitive-data-encryption.md), and
[MPC-577](mpc-577-outbox-atomicity.md).

| Requirement | Component and implementation | Evidence | Residual risk / owner | Status |
| --- | --- | --- | --- | --- |
| JWT authentication | PEO resource server validates configured issuer, JWKS and audience | Synthetic signed-token negative cases and real local Keycloak PKCE/JWKS test, MPC-575 | Missing `exp` is not explicitly rejected; issuer transition and deployed edge need agreement. MPC-495, Identity/platform | Partial |
| Role authorization | PEO requires ADM/AUT/SEC on business methods | Local Keycloak ADM allowed, EST denied; PEO tests | Fine-grained permissions, custom roles and self-service are not agreed. MPC-495, Identity | Partial |
| Tenant isolation | Validated `tid`, `TenantContext`, transaction-local PostgreSQL RLS in PEO; ACA JDBC requires context | PEO real local cross-tenant rejection and PostgreSQL tests; ACA RLS baseline | Privileged PEO relay lists across tenants; ACA lacks authenticated boundary; RLS does not authenticate the DB credential holder. MPC-495, MPC-496, MPC-499, MPC-501 | Partial |
| Confidentiality of personal data | PEO accepts opaque bytes | `DatosPersonalesCifrados` and contract inspection; AES-GCM feasibility PoC | No verified encryption boundary, key ownership, existing-data provenance or approved format. MPC-495, MPC-497, security/platform | Blocked |
| Cryptographic integrity | PEO does not verify the submitted block | Synthetic AES-GCM PoC tests tag, ciphertext, nonce and tenant AAD tampering | No production authentication tag validation; PoC is not an approved contract or KMS integration. MPC-495, MPC-497, platform | Pending |
| Business and Outbox atomicity | PEO uses transaction-bound JDBC; shared store opens a connection directly | Selected real PostgreSQL commit/failure/rollback cases; raw shared source produced an orphan | Shared store unsafe for tested plain source; proxy experiment is a proposal. PEO relay reads a bounded cross-tenant list. MPC-496, MPC-500, platform | Partial |
| Revocation and institution state | Authorizer/Identity code and Valkey contract; PEO lacks independent revocation lookup | Code inspection and authorizer unit tests at baseline | No deployed Gateway-to-PEO verification; publication freshness and access bypass require review. Identity/platform, MPC-495 | Partial |
| Interservice identity | ACA has no authenticated business gRPC boundary | Candidate proto and code inspection | Identity, delegation, authorization, trusted tenant and transport remain undecided. MPC-499, Identity/platform | Pending |
| Sensitive data protection | Restricted responses, tenant RLS and event payload minimization | PEO tests and inspection | Application encryption, approved key lifecycle, audit and incident recovery remain open. MPC-495, MPC-497, platform/security | Partial |

## Coordination by task

- MPC-495: PEO missing-exp validation, permissions, authenticated tenant and
  encryption boundary; agree authorization and revocation behavior with Identity.
- MPC-496: event contracts, all producer/outbox paths, relay concurrency,
  tenant boundary, retries and consumer deduplication.
- MPC-497: negative security tests, encryption and key lifecycle once approved,
  plus end-to-end contract and regression evidence.
- MPC-498: reconcile ACA's historical V1 `svc_app` grant with independent roles;
  approve a Flyway checksum/upgrade plan, not a shared-cluster workaround.
- MPC-499: authenticated ACA adapter and service identity, transport,
  authorization, trusted tenant and error contract.
- MPC-500: agreed ACA event schema, transaction-bound Outbox and relay semantics.
- MPC-501: ACA role/migration, tenant and interface tests against agreed setup.
- Identity/platform: issuer and revocation policy, gateway/direct-access trust,
  institution-state producer, shared Outbox fix, KMS ownership and recovery.

## Reproducibility and limits

`infra/local/modulo-b/test_keycloak_peo.py` uses a uniquely named Compose
project and synthetic accounts, retains its volumes and network, and modifies
only its throwaway realm's token lifetime for the expiry case. It requires
Docker, pinned images, Python and a PEO boot jar built from the intended SHA;
it tests direct Keycloak-to-PEO, not deployed Gateway/Identity/Valkey. The Java
PoC generates ephemeral keys in memory, uses synthetic input and requires JDK 21;
it does not test KMS, rotation or approved encryption. Testcontainers requires
Docker and the relevant images. No full Identity or Keycloak environment was
repeated solely for this consolidation.

## Consolidated checks on the branch

- `:services:people-service:build :services:people-service:integrationTest
  --no-configuration-cache --continue` passed: 44 unit/architecture tests and
  16 integration tests, zero failures and zero skipped. The unit-test task and
  JaCoCo report were restored from Gradle cache; integration tests executed.
  Spotless, Checkstyle and SpotBugs passed. Earlier attempts failed in generated
  `build-logic` inputs / Kotlin compilation before service tasks; the retry passed.
- `PROYECTO=people-service python .github/scripts/verify-quality-gates.py`
  passed architecture and 93.44% domain line coverage (57/61; minimum 80%).
  These reports describe the tested branch, not a merged revision.
- The Java PoC passed its eight reported checks; Python script syntax parsed.
  Prior successful real Keycloak and Identity evidence is reused, not rerun.
  ACA was not modified on the branch and its baseline RLS evidence is reused.
- `python .github/scripts/scan-security.py repo` passed the official Trivy
  tracked-file secret gate. This untracked review document was not in that scan.
- The three commit headers and Jira footers were checked against the available
  local configuration; `npx`/the CI commitlint executable was unavailable, so
  the official commitlint check itself remains pending in CI. `git diff --check`
  passed for the committed branch changes.

## Remote dev comparison

After `git fetch origin`, `origin/dev` was
`21479d315820bbffffd1135ac99f332b995b9c0c`: 105 commits ahead of the
common baseline and three commits unique to MPC-557. `git merge-tree` reported
no textual conflicts; it did not merge or validate a combined build. The
remote changed Identity, its OpenAPI and authorizer contract, Keycloak realm,
Compose, Checkstyle and CI. In particular, the newer authorizer contract has a
session-revocation writer for Identity-managed password sessions; the MPC-575
document accurately reflects its earlier baseline and must not be read as a
current-dev inventory. Institution-state writer remains documented as missing.
Issuer and sign-in changes need a fresh joint review and merged-head validation;
remote source changes do not prove deployed behavior or approve ADR-0038.

## Recommendation

GO to prepare the MPC-578 partial commit and a draft PR clearly identifying the
baseline and open dependencies. NO-GO for a merge-ready PR, complete security
or QA readiness: reconcile the upstream Identity/authorizer changes and rerun
appropriate checks on the actual combined revision first. The shared Outbox
defect and the encryption design remain open; no production fix is included.
