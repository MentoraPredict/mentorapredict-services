# Contracts

Single versioned place for the contracts between services and clients. A contract is written and reviewed **before** the code that implements it. This folder holds files, not Java code, so a service never depends on another service to know its contract (rule H4).

```text
libs/contracts/
├── openapi/<svc>.yaml        HTTP API of a service, OpenAPI 3.1 (DOC-ARQ-09 section 8)
└── avro/<topic>.avdl         events of a Kafka topic, Avro IDL (DOC-ARQ-05 section 3)
```

## HTTP API

Each service generates its server interfaces and DTOs **only from its own file**, at build time, with openapi-generator. The generated code lives in `build/generated` and is never edited or committed. The `mentora.openapi` plugin holds the generator settings; `services/identity-service/build.gradle.kts` shows how a service applies it.

To change the API, edit the YAML first and then build: if the interface changed, the code stops compiling until it follows the contract. The major version goes in the path (`/v1`); compatible changes do not change it.

## gRPC

**Decision (MPC-390):** services do not include an example `.proto` yet. The base `.proto` is created in MPC-134, part of the contract registry (MPC-98).

- **Why:** MPC-134 already covers that file. Adding an example now would duplicate the work and bring the Buf setup into this task.
- **What it does not change:** gRPC remains the main synchronous protocol inside a module and between a facade and its services, and it is never used between modules (DOC-ARQ-09 section 8.2, ADR-0028). This only postpones the file.
- **What MPC-134 follows:** DOC-ARQ-09 section 8.2: `proto/<svc>/v1/<svc>.proto` in this folder, package `mentora.<svc>.v1`, and Buf `lint` and `breaking` on every pull request. Until then, the sample service has no gRPC interface.

## Events

The schemas in `avro/` are the events of the services, for example `avro/mp.a.usuario.v1.avdl`. Topics are named `mp.<svc>.<aggregate>.v<N>`. Java classes are not generated from them, so the schemas have not been compiled yet. The common event envelope belongs to MPC-133, and the compatibility checks in CI to MPC-135.

[Account provisioning events v1](identity/account-events-v1.md) defines the registration snapshot consumed by Identity and the account creation event.

[Module events v1](tenant/module-events-v1.md) defines the events that tenant-service publishes when a module is turned on or off.

[Institution events v1](tenant/institution-events-v1.md) defines the event that tenant-service publishes once, when the data of the institution is complete.

[Audit record events v1](audit/audit-record-events-v1.md) defines the shared topic `mp.audit.registro.v1` that every service writes its access and change records to, and [`openapi/audit-service.yaml`](openapi/audit-service.yaml) the API that reads them (MPC-709).

## Identity and institution contracts (MPC-101)

The following files are available in this repository for review. They are not
yet an approved cross-module contract or a deployed schema registry:

- [Identity and institution contract notes](identity-tenant-proposal.md):
  claims, events, decisions and outstanding questions.
- [Access token claims schema v1](identity/access-token-v1.schema.json): JSON
  Schema for the shape of decoded JWT claims; it does not verify a JWT or grant access.
- [Role catalogue v1](identity/roles-v1.md): base roles and custom-role identifiers.
- [Institution created v1](avro/tenant-institution-created-v1.avsc),
  [module activated v1](avro/tenant-module-activated-v1.avsc), and
  [module deactivated v1](avro/tenant-module-deactivated-v1.avsc): Avro schemas
  for event payloads, without the common envelope.

MPC-138 tracks review with modules B and C. Topic names and partition-key
encoding remain to be agreed. The common event envelope and automated
compatibility checks remain in MPC-133 and MPC-135. The `v1` file names identify
the proposed major version; they do not mean compatibility checks are active.


## Module C contracts (MPC-398, MPC-410, MPC-411, MPC-412)

Module C consumes the general conventions of DOC-ARQ-05 v1.4.0 and DOC-ARQ-09
v1.3.0; it does not define a second envelope, a second catalogue or a second
registry.

### Topic catalogue

[`events/module-c-topics.json`](events/module-c-topics.json) is the canonical
list of the 17 Module C Kafka topics. Each entry records its producer,
aggregate, partition key, partition count, retention, CloudEvents `eventTypes`,
the registered Avro schema (or `null` while the owning producer has not defined
its payload), compatibility mode, data classification and sensitive fields.

Topic names must follow `mp.<svc>.<aggregate>.v<N>`. The producer code in the
topic must match the catalogue owner. Topic names must be unique, and the
partition key must identify the aggregate rather than `tenantId`. The validator
also rejects missing or undocumented entries, invalid partition counts, invalid
retention values and placeholder schemas for services without an approved
event.

### Service ownership and ACL

[`events/module-c-service-topics.json`](events/module-c-service-topics.json)
lists, for the ten services (`aul`, `cnt`, `asg`, `cue`, `grd`, `att`, `atc`,
`anl`, `rpt`, `rsk`), which topics each one produces and consumes. From that
matrix the validator derives a least-privilege ACL:

- every catalogue topic has exactly one producer;
- a service cannot produce a topic owned by another service;
- `mp.aul.actividad.v1` is restricted to `rsk` as direct reader; analytics
  receives it through lake ingestion instead of a second direct subscription;
- external topics (`mp.aca.`, `mp.peo.`, `mp.enr.`, `mp.fil.`, `mp.cnv.`) may
  only be consumed, never produced by Module C.

### Avro payload schemas

[`avro/module-c/`](avro/module-c/) holds one `.avsc` per event published by an
approved producer. Only the schemas of producers whose payload is already
defined are registered; a topic without an approved producer stays
`schemaStatus: pending-owner-schema` and has **no** placeholder file. The
current registered set is AUL (`aula`, `unidad`, `anuncio`, `actividad`), CNT
(`contenido`), ASG (`tarea`) and ATT (`asistencia`, `justificacion`). Adding a
producer means adding its schema and flipping its catalogue entry; it never
means creating empty schemas.

The payload never repeats a CloudEvents attribute (`id`, `type`, `source`,
`time`, `specversion`, `datacontenttype`, `dataschema`, `tenantid`, `subject`,
`aggregateversion`, `correlationid`, `causationid`, `traceparent`, `actor`).
The envelope owns them; `tenantId` in particular is **not** a payload field and
is **not** a partition key. Serialization is Avro binary against the shared
Schema Registry with `BACKWARD_TRANSITIVE`; there is no JSON production
contract. Incompatible changes are published as `v2` with dual publication and
consumer-before-producer deployment.

### OpenAPI facade

Module C publishes a single public OpenAPI 3.1 facade, owned by AUL:
[`openapi/classroom-service.yaml`](openapi/classroom-service.yaml). The other
routes (ATT, GRD, RSK, ANL, ...) are published inside that facade and translated
to gRPC internally. [`openapi/attendance-service.yaml`](openapi/attendance-service.yaml),
[`openapi/content-service.yaml`](openapi/content-service.yaml) and
[`openapi/assignment-service.yaml`](openapi/assignment-service.yaml) are
internal composition fragments for ATT, CNT and ASG ownership; they are **not**
a second public REST deployment and must not expose a controller or Swagger UI.
The CNT fragment covers T-S2-01 (contents, immutable versions and quarantine)
and T-S2-02 (signed upload links, upload/antivirus saga, reconciliation report
and reprocess). The ASG fragment covers T-S2-04 (assignments, optional rubric,
controlled publication and the institutional due date).

### Checks

All Module C validation runs inside the existing shared contracts check; there
is no Module C-specific workflow, Schema Registry, broker or pipeline:

```bash
./gradlew :libs:contracts:check -PpythonExecutable=python
```

This runs four validators/tests: topic naming (`lint_module_c_topics.py`),
the Avro/envelope/ACL validator (`lint_module_c_contracts.py`) and their unit
tests. The validator is intentionally dependency-free; the shared Module A
Schema Registry remains the authority for `BACKWARD_TRANSITIVE` at registration
time.
