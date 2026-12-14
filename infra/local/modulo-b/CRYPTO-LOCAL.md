# PEO cryptographic infrastructure (MPC-573/MPC-576)

The candidate `/v2/personas` registration and update endpoints use this opt-in
infrastructure. The existing v1 contract is unchanged; historical opaque bytes
are not authenticated or migrated. The candidate has no plaintext read endpoint.
Security and service owners must approve the new contract and its deployment.

The binary envelope is big-endian: magic `PEO1` (4 bytes), format `1` (32-bit),
UTF-8 key ID length (32-bit) and bytes, key version (32-bit), 12-byte nonce,
ciphertext length (32-bit), then AES-GCM ciphertext including the 16-byte tag.
IDs are at most 256 encoded bytes, ciphertext is at most 1,048,592 bytes and
trailing or malformed data is rejected. Parsing is not authentication: `abrir`
verifies the tag with trusted tenant, record and purpose AAD. Unknown references,
formats, wrong context or modified ciphertext fail closed.

To opt in, supply Spring properties `peo.crypto.local.enabled=true`,
`peo.crypto.local.directory` (absolute path), optional `peo.crypto.local.usage-directory`
(defaults to the key directory), `peo.crypto.local.active` (for
example `local:2`), `peo.crypto.local.allowed` (for example `local:1,local:2`)
and `peo.crypto.local.max-encryptions` (1 to 1000000). With the flag absent,
no provider or encryption bean is registered. Only enable it when all settings
and externally provisioned files are available. The directory must be private,
outside the checkout, build context and image, and mounted read-only for key
files and read-write for usage counters. On a filesystem without POSIX permission
support the local provider refuses to start. Each regular, non-symlink file must
deny all group and other permissions and be accessible to the application UID.

The REST candidate is independently disabled unless `peo.crypto.api.enabled=true`.
Enabling it without a configured encryption provider fails startup. It requires a
validated bearer JWT, an authorized ADM/AUT/SEC role and a secure servlet request;
HTTP is rejected before authentication and request-body binding. Use direct TLS
to the service or an explicitly reviewed trusted proxy configuration that prevents
clients from spoofing forwarded scheme headers. Never rely on untrusted forwarded
headers. Request bodies and plaintext must be excluded from proxy/access logs,
tracing and error reporting. The old v1 endpoint still accepts its existing
pre-encrypted input and does not validate historical ciphertext authenticity.

For each allowed reference `id:version`, provision `id.version.key`: exactly
32 random key bytes encoded in Base64, optionally followed by a newline. Each
active key additionally needs `id.version.usage`, initialized to the single ASCII
byte `0` **once when that key is first created**. The provider appends one byte
and forces it to durable storage under an exclusive file lock before encryption;
the count is limited to the configured maximum. Failed encryptions consume a use.
An in-process lock serializes threads and the file lock coordinates processes on
the same supported filesystem. The forced append happens before encryption and is
not rolled back with the database transaction: failures may consume capacity but
must never restore a reservation. A power loss or rollback of the counter storage
cannot be ruled out by this code; after an uncertain restore or filesystem failure,
retire the affected key for encryption. These guarantees require reliable shared
filesystem locks and durable writes and have not been verified in deployment.
Do not create or reset a missing/corrupt counter for an existing key: retire the
key for encryption and retain it only for decryption. Never log keys, plaintext,
envelopes, or paths containing sensitive information.

The limit is a conservative operational ceiling, not a proof of nonce uniqueness.
All processes using the same key must share a reliable locking and durable counter
filesystem; never copy the key to an independent counter, roll a counter back
from backup, or reuse key bytes under another reference. If this cannot be assured,
do not encrypt. Restore keys for decryption only and rotate to a fresh key and
counter before further writes. Monitor usage externally; rotate before exhaustion.
Keep old key versions allowed and backed up for decryption, re-encrypt under the
new version through an authorized migration, verify recovery, and retire old keys
only after retention and backup requirements are met. Securely protect backups
and restrict filesystem access; the application cannot defend against an operator
who replaces keys or rolls back the counter.

`GestorClaves` is a key-resolution boundary, not an AWS KMS implementation. A
future adapter can unwrap externally registered data keys using KMS with IAM and
encryption context, and must provide a durable shared usage reservation. It must
not export KMS key material or trust envelope references without an allowlist.
Per-record KMS-wrapped DEKs would require a reviewed new envelope version and
port extension. No AWS configuration or resources are created here.

Directed tests, after authorization to run Gradle:

```powershell
.\gradlew.bat :services:people-service:test --tests "ec.edu.mentora.peo.infrastructure.crypto.SobreAesGcmTest" --tests "ec.edu.mentora.peo.infrastructure.crypto.CifradoPersonalTest"
.\gradlew.bat :services:people-service:test --tests "ec.edu.mentora.peo.application.PersonasCifradoBackendServiceTest" --tests "ec.edu.mentora.peo.interfaces.TransporteSeguroPersonasFilterTest"
```
