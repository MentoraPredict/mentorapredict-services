# Module C event contracts

This directory holds the Module C-owned Avro **payload** contracts. It does not
own the shared CloudEvents envelope, the Schema Registry, the broker or the
catalogue; those belong to the Module A contract registry (MPC-98 / MPC-133).
It only registers the payload of producers that are actually approved.

## Source of truth

- Envelope, topic naming, compatibility and delivery: **DOC-ARQ-05 v1.4.0**
  section 3.
- API design and the single public facade: **DOC-ARQ-09 v1.3.0**.
- Services and resource ownership: **DOC-ARQ-04**.
- Module C topic set and service responsibilities: **DOC-C-ARQ-05** section 2
  and **DOC-C-ARQ-10**, only as a complement to the general documents.

DOC-C-ARQ-05 v1.0.0 names and the Terraform topic names are historical; the
general catalogue wins when they disagree.

## Scope

There is one `.avsc` file per event published by an approved producer. The
number is **not** fixed in advance: it is derived from the general catalogue and
from the producers that exist. A topic whose producer has not defined its
payload is `pending-owner-schema` in
[`../../events/module-c-topics.json`](../../events/module-c-topics.json) and has
**no** placeholder file.

### Registered schemas

| Topic | Producer | Events (top-level union) | Partition key | Retention |
| --- | --- | --- | --- | --- |
| `mp.aul.aula.v1` | AUL | `AulaCreada`, `EstudianteMatriculado`, `EstudianteRetirado`, `AulaCerrada` | `aulaId` | 7 days |
| `mp.aul.unidad.v1` | AUL | `UnidadPublicada` | `aulaId` | 7 days |
| `mp.aul.anuncio.v1` | AUL | `AnuncioPublicado` | `aulaId` | 7 days |
| `mp.aul.actividad.v1` | AUL | `ActividadRegistrada` | `aulaId` | 30 days |
| `mp.cnt.contenido.v1` | CNT | `ContenidoPublicado`, `ContenidoVersionado`, `ContenidoEnCuarentena` | `contenidoId` | 7 days |
| `mp.asg.tarea.v1` | ASG | `TareaPublicada` | `aulaId` | 7 days |
| `mp.att.asistencia.v1` | ATT | `SesionAbierta`, `AsistenciaRegistrada`, `SesionCerrada` | `sesionId` | 30 days |
| `mp.att.justificacion.v1` | ATT | `JustificacionSolicitada`, `JustificacionAprobada`, `JustificacionRechazada` | `justificacionId` | 30 days |

### Pending owner schema

The other nine Module C topics (`cue`, `grd`, `atc`, `anl`, `rpt`, `rsk`, and the
pending `mp.asg.entrega.v1`) are registered in the catalogue without a schema. Their owning service must add
the payload and flip its catalogue entry when it implements the producer;
creating empty schemas now would invent contracts nobody approved.

## Envelope and payload

The CloudEvents 1.0 attributes travel both as Kafka **headers** and in the
envelope: `id`, `type`, `source`, `time`, `specversion`, `datacontenttype`,
`dataschema`, `tenantid`, `subject`, `correlationid`, `causationid`,
`traceparent`, plus `aggregateversion` and `actor` when applicable. The domain
payload travels as `data`.

The payload **must not** repeat any of those attributes. In particular
`tenantId` is not a payload field and is never the partition key; the aggregate
identifier from the catalogue is. Serialization is Avro binary against the
shared Schema Registry; JSON is not a production contract.

## Compatibility and rollout

- Compatibility is `BACKWARD_TRANSITIVE` per subject in the shared registry.
- New fields need defaults; do not rename, retype or remove fields within a
  topic version.
- An incompatible change is a new major topic (`v2`) with dual publication of
  `v1` and `v2` until consumers migrate.
- Consumers are deployed before producers that emit the change.
- Delivery is at least once; consumers are idempotent by the envelope event
  `id`.

## Ownership and ACL

The produced/consumed matrix for the ten services is in
[`../../events/module-c-service-topics.json`](../../events/module-c-service-topics.json).
The validator derives a least-privilege ACL from it: one producer per topic, no
cross-service production, external topics consumed only, and
`mp.aul.actividad.v1` restricted to `rsk` as direct reader (analytics receives
it through lake ingestion).

## Validation

Module C has no workflow of its own. Validation runs inside the existing shared
contracts check:

```bash
./gradlew :libs:contracts:check -PpythonExecutable=python
```

This runs:

- `.github/scripts/lint_module_c_topics.py`: topic names, ownership, partition
  key and metadata.
- `.github/scripts/lint_module_c_contracts.py`: Avro structure, event-union vs
  catalogue `eventTypes`, forbidden envelope attributes, partition key present,
  UTC timestamp, `BACKWARD_TRANSITIVE` compatibility between file versions,
  placeholder rejection, OpenAPI facade scope and service ACL.
- The unit tests for both validators.

The validator is dependency-free and is a pre-registration gate. The shared
Module A Schema Registry remains the authority for real `BACKWARD_TRANSITIVE`
registration.

## Follow-up (not part of this change)

The AUL and CNT outbox relays still emit JSON with
`datacontenttype: application/json`, `source: urn:mentora:<service>` and without
`dataschema`, `causationid`, `traceparent` or `aggregateversion`. Migrating the
runtime relay to Avro and the full envelope belongs to the Module A envelope
implementation (MPC-133) and the producer work; it is recorded here so the gap
is not mistaken for a completed contract.
