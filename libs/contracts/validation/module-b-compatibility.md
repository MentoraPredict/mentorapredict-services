# MPC-570: Module B compatibility after origin/dev integration

Status: PENDING APPROVAL. The baseline is origin/dev `26cb503c64231088b49dd371ef04ec2a1ac80ca3`. A valid schema does not establish transport, semantics, security or functional integration. The active PEO and ACA Avro files remain identical to that baseline.

| Contract | Syntax | Structure | Transport | Semantics | Functional integration |
| --- | --- | --- | --- | --- | --- |
| PEO OpenAPI | COMPATIBLE: OpenAPI validator | COMPATIBLE with dev: annotations and examples only; nine operations | NOT VERIFIED | NOT VERIFIED: auth, errors and pagination need runtime checks | NOT VERIFIED |
| ACA gRPC candidate | NOT VERIFIED for the revised candidate | Changed ActivatePeriod request type and required expected-version behavior; deployed or external clients not verified | NOT VERIFIED; server and clients not implemented | NOT VERIFIED: identity, authorization, tenant, errors and rollout pending | NOT IMPLEMENTED |
| PEO to IDN snapshot | COMPATIBLE: canonical IDL compiles | INCOMPATIBLE: distinct event and fields | INCOMPATIBLE: JSON envelope and Kafka key differ | NOT VERIFIED: estado is not established as registered; monotonic revision missing | NOT VERIFIED |
| ACA period and parallel to classroom | COMPATIBLE: active IDLs compile | COMPATIBLE with current classroom payload fields by static comparison; date serialization still needs testing | NOT VERIFIED end to end; classroom consumes JSON | NOT VERIFIED with an ACA publisher | NOT VERIFIED |
| Historical ACA structure proposal | Historical IDL compiles in isolation | INCOMPATIBLE with active ACA records of the same full names | NOT VERIFIED | NOT VERIFIED | NOT IMPLEMENTED; excluded from active schemas |

## PEO and IDN

PEO publishes `EVT-PEO-PersonaRegistrada` with `personaId` and `estado`, using a JSON envelope and tenant key. IDN expects a CloudEvents JSON snapshot `EVT-PEO-PersonaRegistroActualizado` with `personId`, positive monotonic `revision`, boolean `registered`, and key `tenantId:personId`. IDN checks `specversion`, `source`, `type` and `tenantid`; PEO does not produce the expected snapshot. The canonical Avro file retains both records from dev, but neither the IDL nor a syntactic check supplies the missing producer or guarantees compatibility. Agreement on snapshot meaning, initial state, revision persistence, envelope, key, delivery and migration is required.

## ACA and classroom

The active `mp.aca.periodo.v1.avdl` and `mp.aca.paralelo.v1.avdl` are unchanged from dev. Their `PeriodoAbierto` and `ParaleloCreado` fields match the current classroom Java payload records by inspection, subject to JSON date and UUID handling and runtime domain constraints. Classroom has Kafka JSON listeners; this does not prove an ACA publisher or end-to-end integration. The former ACA structure proposal defined the same fully qualified record names with incompatible fields. It is preserved only in [historical documentation](../../../docs/contracts/mpc-569-aca-estructura-historica.md), not in active schema discovery. No version is assigned to a replacement.

## OpenAPI and gRPC

The PEO OpenAPI diff from dev only adds descriptive text and examples. Current PEO controllers implement the generated interfaces and protect operations with ADM, AUT and SEC; exception handlers use generic ProblemDetail responses. This is static evidence, not an authorization, error, paging, encryption or tenant isolation test. Base64 alone does not prove encryption. See [PEO notes](../openapi/people-service-notes.md).

All 17 candidate RPCs correspond to ACA application ports; none has an implemented gRPC adapter or client. The shared Gradle contract source set now includes ACA and ATT generation; execution and CI results for the revised candidate remain unverified. Period and capacity versions use `int64` / Java `long`. The period version fields are additive at the message level, but requiring presence changes behavior and changing the ActivatePeriod request changes the generated RPC API. External consumers are not confirmed. ACA Buf lint/breaking is not enabled: the existing base proto would expose the deliberate RPC type break; owners must agree a baseline and rollout before enabling a breaking gate. Identity, tenant, authorization, error mapping and pagination remain open. See [ACA candidate](../proto/academic-service/v1/README.md).

## Reproducible local checks

Requires Java, Avro Tools, Python with PyYAML, fastavro and openapi-spec-validator, and protoc. Generate the canonical PEO and active ACA period AVPR files, then run:

```powershell
java -jar $avroTools idl libs/contracts/avro/mp.b.persona.v1.avdl $peoAvpr
java -jar $avroTools idl libs/contracts/avro/mp.aca.periodo.v1.avdl $periodAvpr
python libs/contracts/validation/module-b-check.py $peoAvpr $periodAvpr $peoAvpr --avro-tools $avroTools
protoc -I libs/contracts/proto --descriptor_set_out=$descriptor --java_out=$javaDir libs/contracts/proto/academic-service/v1/academic-service.proto
./gradlew :libs:contracts:check :services:people-service:openApiGenerate
```

The script compiles all active IDLs, inspects active AVSC files for conflicting named definitions, validates OpenAPI and tests selected Avro resolutions. It is not an exhaustive compatibility check or a broker test. The Gradle task is the repository's official contracts check; it is not an Avro registry compatibility gate.

Pending coordination: PEO/IDN snapshot and migration; ACA and classroom event ownership and transport; gRPC identity, authorization, tenant and errors; PEO security and data protection; outbox atomicity (MPC-577).
