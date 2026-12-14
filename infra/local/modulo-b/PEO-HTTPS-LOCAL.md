# Synthetic local PEO v2 with HTTPS

This optional overlay is for an isolated local installation with synthetic data.
It changes PEO's published endpoint to HTTPS; legacy v1 routes remain available
over HTTPS. Identity's existing loopback HTTP endpoint is used for the local
emergency sign-in only. Check the Docker context and installation before use.
The overlay is an operator opt-in; it cannot enforce that request content is synthetic.

Build fresh PEO and Identity images from the current code before activation.
Identity, people-postgres, Kafka and the shared network must already be running;
PEO database credentials must match the existing roles. ACA is independent.
The init container runs without networking, as root solely to establish ownership
for UID 10001. It creates the CA private key in a separate persistent volume,
the PEO key and TLS material in a volume mounted read-only by PEO, and an
independent writable usage volume. Existing material is never overwritten; an
incomplete set fails instead of regenerating a key or counter. Do not delete,
restore independently, or reset these volumes. Follow CRYPTO-LOCAL.md on loss,
uncertain durability and rotation. This is not a production key management system.

From PowerShell at the repository root, after authorizing Docker:

```powershell
docker build -f services/identity-service/Dockerfile -t mentorapredict/identity-service:local .
docker build -f services/people-service/Dockerfile -t mentorapredict/people-service:local .
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile crypto-setup run --rm peo-crypto-init
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile peo config --quiet
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile peo up -d --wait people-service
$env:PEO_SYNTHETIC_LOCAL = 'yes'
python infra/local/modulo-b/verify-peo-v2.py
Remove-Item Env:PEO_SYNTHETIC_LOCAL
```

The script prompts for an already activated Identity emergency administrator,
password and current one-time code, and for the `peo_app` database password.
It signs in to Identity, validates HTTPS against the CA copied from the local
volume mounted in the running PEO container in memory, calls PEO v2 to register and update a fictional value,
then queries only a fingerprint and envelope header under the installation's
tenant with the application role. It never inserts people with SQL. The header
and changed fingerprint are not independent proof of authentication or secure
decryption. The script creates a persistent synthetic person and does not delete it.
No token, password, personal data, key, or ciphertext is printed intentionally.

PEO's certificate includes localhost and people-service. Its CA can be used as a
trust anchor for future local TLS, but ACA requires its own server certificate,
approved JWT issuer over HTTPS, authorization policy and PEO credentials before
gRPC can be enabled. The current overlay does not enable that integration.
The probe depends on `openssl` in the selected runtime image; confirm it and the
Spring Boot PEM settings during the first authorized build and startup. No live
Compose, JWT, certificate or persistence verification was performed while
preparing these files.

If TLS validation fails, the script reports OpenSSL's `verify_code` and
`verify_message`. Inspect only public certificate metadata and verify its chain
and `localhost` SAN with the same CA used by PEO:

```powershell
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile peo exec -T people-service openssl x509 -in /run/peo-crypto/keys/server.crt -noout -subject -issuer -dates -ext subjectAltName
docker compose -f compose.modulo-b.yml -f compose.modulo-b.peo.yml -f compose.modulo-b.peo-crypto.yml --profile peo exec -T people-service openssl verify -x509_strict -CAfile /run/peo-crypto/keys/ca-strict.crt -verify_hostname localhost /run/peo-crypto/keys/server.crt
```

To address an existing CA without the required CA key-usage extension, rerun
`peo-crypto-init` with the setup command above. It creates a separate public
`ca-strict.crt` using the existing CA key and subject, checks the existing server
certificate under strict validation, and preserves all existing certificates,
private keys and counters. If strict verification fails, it stops without creating
the new CA file; inspect the failure before further changes. Python and the PEO
health check use this strict CA. New initializations also include CA key usage.

The configured generator includes `localhost` in the SAN, but inspect the
existing certificate rather than assuming it came from the current generator.
If the certificate is expired, mismatched or signed by another CA, stop and
repair or rotate the certificate separately. Never reset the encryption key or
usage counter to repair TLS. A successful verification inside the container does
not prove the host port reaches that container; check the host's endpoint too.
