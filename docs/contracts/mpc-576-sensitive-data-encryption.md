# MPC-576: sensitive data encryption assessment

> Integration review: this assessment and PoC refer to the historical baseline
> below. `origin/dev` `2330a3a79ca403d80a9bd9a48f0cf7f71464c1a1` does not
> change PEO production code; Identity and infrastructure have evolved, but no
> approved PEO encryption boundary, key lifecycle or KMS integration has been
> established by this merge. Identity now nests `SecretSeal` in
> `ProviderSecretProtection.java`: it protects provider credentials with a
> separate configured key and tenant-bound owner AAD; `EmergencySecretsConfiguration`
> also uses it for second factors. `Argon2PasswordHash` is now nested there.
> These remain Identity internals, not an approved PEO data-encryption API. The
> historical standalone class paths below refer to the prior baseline.

Baseline: `66f42a9330764539fc0a8787573c04a40fa5851a`. **Status: proposal and
local feasibility evidence, not an approved cryptographic contract or production
implementation.** No key, plaintext or cloud resource is provisioned here.

## PEO data path observed

| Stage | Implementation and implication |
| --- | --- |
| API | `libs/contracts/openapi/people-service.yaml`, schema `DatosCifrados`: `format: byte`, nonempty, described as encrypted before submission. Base64 encodes bytes; it supplies neither confidentiality nor authentication. The contract does not identify an algorithm, key, nonce, version or approved encrypting client. |
| Input | `PersonasController` passes generated DTO bytes to the application. `DatosPersonalesCifrados` rejects null/empty bytes and makes defensive copies; it does not parse, decrypt or verify a tag. Its comment calls the value authenticated, but the implementation cannot establish that property. Arbitrary nonempty bytes, including the synthetic bytes in earlier API tests, are accepted. |
| Persistence | `PersonaCommandsJdbcAdapter` inserts or updates `persona.datos_cifrados` (`bytea`); the V1 SQL checks nonempty bytes, tenant keys and forced RLS. Neither JDBC nor the database proves ciphertext authenticity. |
| Read | `PersonaQueriesJdbcAdapter` selects identifiers, state and profile roles; `PersonaRestMapper` returns a summary. The current API does not read, decrypt or return the personal-data block. No recovery/decryption flow is implemented. |
| Events | `EventosPeo` publishes IDs and state for person registration/update, not the block. `PublicacionOutboxIT` asserts absence of `datosCifrados` in a published event. This is not proof that all future events or logging are safe. |
| Errors/logs | `ManejadorErroresPeo` returns generic details for the handled failures. No application log of this block was found by source inspection; the Kafka relay logs an event ID and exception. Framework, infrastructure and unexpected-exception logging have not been exhaustively verified. |

The intended producer is described only as encrypting before submission; no
approved producer implementation, interoperable format, personal-data key
provisioning or key recovery mechanism was identified in the inspected sources.
There is no cryptographic guarantee for existing stored bytes. Do not treat the
synthetic test payload as encrypted personal data or use it for PEO seeds.

## Existing primitives and infrastructure

- `services/identity-service/.../crypto/SecretSeal.java` uses JCA AES-256-GCM,
  a random 12-byte nonce, 128-bit tag and owner text as AAD for second-factor
  secrets. `SecondFactors` reads a 32-byte base64 key from a configured file;
  the local Identity Compose setup creates and preserves that key in its own
  volume. This is a package-private Identity component and its `v1:` format has
  no personal-data key lifecycle contract. It is an implementation reference,
  not a shared PEO library or permission to reuse Identity's key.
  `TotpSecondFactorTest` checks a different owner cannot open a secret.
- `Argon2PasswordHash` hashes passwords for verification, rather than providing
  reversible encryption. `SigningKeyConfiguration` and `NimbusAccessTokenIssuer`
  manage JWT signing keys and signatures, not personal-data encryption. HMAC in
  `Totp` supports second-factor verification, not general data encryption.
- No general-purpose personal-data encryption service or key-management API was
  found in the inspected `libs` or service sources. Shared `TenantContext`
  supplies context but is not a cryptographic key or authorization mechanism.
- `infra/terraform/modules/modulo-c-service` declares service KMS keys, database
  credentials in Secrets Manager, optional secret rotation and scoped IAM;
  `modulo-c-data` configures encryption at rest for its data services. These are
  Module C infrastructure examples, not a provisioned or approved PEO key
  hierarchy. RDS/volume encryption protects storage at rest but does not verify
  PEO's application ciphertext. `compositions/60-platform/README.md` documents
  ECS secret references and notes that secret files are not yet covered.
  Actual AWS resources, policies, backups and rotation were not inspected or
  deployed.

## Minimal candidate for owner review

PEO now has an isolated candidate `infrastructure/crypto/SobreAesGcm`, without
Spring wiring, storage integration, key provider or approved interchange format.
It accepts externally supplied 32-byte keys and returns an in-memory versioned
envelope with key identifier/version, random 96-bit nonce and ciphertext/tag.
Tenant, record, purpose, format and key reference are encoded in AAD. The caller
must derive context from trusted authorization and select the key via its trusted
key registry; an envelope's reference alone grants no permission to use a key.
GCM nonce generation is random: collision probability and per-key encryption
limits require an operational policy, and randomness does not prove uniqueness.
Existing opaque data is not interpreted or migrated. This candidate does not
change the current pre-encrypted input boundary or authorize production use.

Use a standard, maintained authenticated-encryption implementation, such as JCA
AES-256-GCM, with a fresh 96-bit cryptographically random nonce per encryption
and a 128-bit tag. Authenticate an unambiguous, canonical encoding of the
trusted tenant, record identity, purpose and format version as AAD; derive the
expected context from the authorized request and persisted record, never from
an untrusted envelope alone. Tenant-bound AAD detects cross-context substitution;
it does not replace authorization, RLS or per-tenant key separation.

Propose envelope encryption: generate a fresh data-encryption key (DEK) for an
agreed unit of data and wrap it under an approved KMS key-encryption key (KEK).
Store a versioned envelope containing the encrypted DEK, immutable key identity,
nonce, ciphertext and tag; authenticate metadata or bind it using the KMS
encryption context. Keep plaintext keys only in controlled memory and never in
Git, logs or API errors. Apply least-privilege workload identity and explicit
tenant/context authorization before unwrap. KMS and Secrets Manager are
different mechanisms: the latter can hold service secrets but is not itself a
field-level encryption design. No implementation or policy is authorized here.

Agree nonce uniqueness bounds per DEK, key rotation and rewrapping versus
reencryption, recovery and disaster testing, audit, key revocation/deletion and
availability failure behavior. Preserve old decrypt capability during migration;
never assume current opaque rows are authentic ciphertext. Define handling of
legacy/unknown values, backup and rollback before any conversion. Avoid logging
plaintext, keys, ciphertext and raw exception details; test actual error paths.

**Boundary decision remains open:** the existing OpenAPI expects data encrypted
before submission, while a server-side envelope design would change that trust
boundary and require a reviewed contract and secure transport. Alternatively,
an authorized upstream encryptor needs a safe way to obtain or wrap DEKs and a
clear identity/tenant binding. Neither approach is selected or approved here.
Coordinate input/output, permitted readers, format/version, encryption boundary,
data classification, retention, key ownership and cost with PEO, platform and
security owners. PEO business and contract changes belong to MPC-495/MPC-497 as
appropriate. Do not expose decrypted data until authorization is specified.

## Isolated feasibility test

Run from the repository root with Java 21:

```powershell
java infra/local/modulo-b/Mpc576CryptoPoc.java
```

The standalone source uses ephemeral in-memory keys and synthetic data, with no
dependency on PEO, Identity, databases or AWS. It checks round trip, wrong key,
wrong tenant AAD, modified ciphertext, tag and nonce, and a generic error with
no underlying cause; it samples 1,000 SecureRandom nonces and checks their
length and observed uniqueness. A sample cannot prove nonce uniqueness or a
production usage bound. The experiment does not exercise envelope encryption,
KMS, key persistence, rotation, recovery, production exception handling or
client interoperability. It defines no accepted wire format and does not make
the PEO implementation safe for real personal data.

Local result at this baseline: all eight reported checks passed. In addition,
the existing PEO `DatosPersonalesDomainTest`, `ContratoEventosPeoTest` and
`RespuestaPersonasApiTest` passed 5 tests, and Identity's existing
`TotpSecondFactorTest` passed 4 tests; none failed or was skipped. They were run
with the respective `:services:people-service:test` and
`:services:identity-service:test` tasks and Gradle `--tests` filters. These
selected tests do not prove the complete production encryption flow. No
production files, shared libraries, contracts or migrations were modified.
