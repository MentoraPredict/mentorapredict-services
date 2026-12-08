# classroom-service (AUL)

## Responsibility

Classrooms, classroom enrollment, units, announcements and activity. It is the aggregate root of the module.

It does not do: Content, assignments, grades, attendance or reports.

## Module C position

- Code: AUL
- Level: 1
- Implementation order: 1
- Database: aula_db (db-aul)
- Role: REST facade of Module C

## Published topics

| Topic | Events |
| --- | --- |
| `mp.aul.aula.v1` | AulaCreada, EstudianteMatriculado, EstudianteRetirado, AulaCerrada |
| `mp.aul.unidad.v1` | UnidadPublicada |
| `mp.aul.anuncio.v1` | AnuncioPublicado |
| `mp.aul.actividad.v1` | ActividadRegistrada |

## REST API

The facade is generated from `libs/contracts/openapi/classroom-service.yaml` (OpenAPI 3.1) and
served under `/v1`. Every route requires a bearer token issued by Module A; the actor, the
institution and its roles come from the `sub`, `tid` and `roles` claims.

| Method | Path | Who can call it |
| --- | --- | --- |
| `GET` | `/v1/aulas?anioLectivo=` | A teacher (own classrooms) or an administrator (the institution). |
| `POST` | `/v1/aulas` | The titular teacher or an administrator. |
| `GET` | `/v1/aulas/{aulaId}` | The titular teacher, an administrator, a member or a representative. |
| `POST` | `/v1/aulas/{aulaId}/cierre` | The titular teacher or an administrator. |
| `GET` | `/v1/aulas/{aulaId}/miembros` | The titular teacher, an administrator, a member or a representative. |
| `POST` | `/v1/aulas/{aulaId}/miembros` | The titular teacher or an administrator. |
| `DELETE` | `/v1/aulas/{aulaId}/miembros/{estudianteId}` | The titular teacher or an administrator. |

### Units, announcements, calendar and activity (MPC-422)

| Method | Path | Who can call it |
| --- | --- | --- |
| `GET` | `/v1/aulas/{aulaId}/unidades` | A member, the titular teacher or an administrator. |
| `POST` | `/v1/aulas/{aulaId}/unidades` | The titular teacher or an administrator. |
| `GET` | `/v1/aulas/{aulaId}/anuncios` | A member, the titular teacher or an administrator. Representatives are excluded. |
| `POST` | `/v1/aulas/{aulaId}/anuncios` | The titular teacher or an administrator. |
| `GET` | `/v1/aulas/{aulaId}/calendario-del-aula?desde=&hasta=` | A member, a representative, the titular teacher or an administrator. |
| `POST` | `/v1/aulas/{aulaId}/calendario-del-aula` | The titular teacher or an administrator. |
| `GET` | `/v1/calendario-del-aula?desde=&hasta=` | The agenda of every classroom visible to the actor. |
| `GET` | `/v1/aulas/{aulaId}/actividad-del-aula?desde=&hasta=` | The titular teacher or an administrator. |
| `POST` | `/v1/aulas/{aulaId}/actividad-del-aula` | A member, the titular teacher or an administrator. Representatives are excluded. |

The three `POST` routes that create a resource require an `Idempotency-Key` header, exactly like
`POST /v1/aulas`. Activity counters are an increment of the current hour, so they use no key.
Every write is rejected with `409` when the classroom is closed.

Announcements are only visible to the members of the classroom: the titular teacher, the enrolled
students and the administrators. A representative can read the classroom, its members and its
calendar, but not its announcements. The announcement event carries only a summary (`anuncioId`,
`aulaId`, `autorId`, `titulo`, `fijado`, `publicadoEn`); the messaging service decides the
notification and the full text never leaves the service. The event carries no recipient list: a
consumer resolves the classroom ACL through the AUL API (members, titular teacher, administrators)
and must never derive the audience from the payload.

`POST /v1/aulas/{aulaId}/actividad-del-aula` adds aggregate counters of the whole classroom to the
current hour. The payload has no text, IP address, device or student identifier, and at least one
counter must be greater than zero. `GET` returns the same per-hour counters, restricted to the
titular teacher and the administrators.

`POST` of a unit, an announcement or a calendar entry invalidates the cached views of that
classroom through `CacheAulaPort`. The Valkey adapter is enabled with
`mentora.cache.habilitado=true` (`CACHE_ENABLED`); without Valkey a no-op adapter is used and the
service behaves the same.

A closed classroom keeps answering reads, but enrollment, withdrawal, content changes and a
second closure answer `409`; repeating the closure is safe and emits no second event. Errors use
RFC 9457 problem details (`application/problem+json`) with a stable `code`.

Every write records its event in `aul.outbox`, with the topic of its aggregate, inside the same
transaction. `OutboxAulRelay` publishes each pending row to the topic named by the row
(`mp.aul.aula.v1`, `mp.aul.unidad.v1`, `mp.aul.anuncio.v1` or `mp.aul.actividad.v1`) as a
CloudEvents-like JSON envelope, one partition key per classroom, and marks it published. The
scheduled relay is disabled by default (`mentora.events.enabled=false`); the bean is always
present so an operation can drain the outbox on demand with `OutboxAulRelay.publicarAhora()`.

### Hourly activity batch

Clicks of the current hour keep incrementing one open bucket in `aul.actividad_hora`. The batch
`LoteActividadService` publishes only closed buckets (`hora` earlier than the start of the current
hour), writing exactly one `ActividadRegistrada` event per classroom and hour. It is disabled
by default (`mentora.activity.batch-enabled=false`); when enabled, `ActividadBatchScheduler` runs
it every `mentora.activity.batch-delay-ms` (one hour by default). The publication mark and the
outbox row commit together, so a broker failure leaves the bucket pending for the next run without
duplicating the event. `aul.actividad_tenant` lists the institutions with buckets, which lets the
batch find them without reading the RLS-protected table first.


## Consumed topics

| Topic (default) | Purpose |
| --- | --- |
| `mp.peo.persona.v1` | Keeps the minimal display name of people and the representative links. |
| `mp.enr.matricula.v1` | Adds, removes and transfers students between classrooms. |
| `mp.aca.periodo.v1` | Opens and closes the classrooms of its school year. |
| `mp.aca.paralelo.v1` | Keeps the local copy of each section. |
| `mp.aca.distributivo.v1` | Creates one classroom per assigned subject and assigns its titular teacher. |
| `mp.aca.horario.v1` | Keeps the current schedule version of each section. |

Topic and group names are configuration (`aul.eventos.topicos.*`, `aul.eventos.grupos.*`), so an
environment can point them to the final names without a code change. The defaults follow the
`mp.<service>.<aggregate>.v1` convention of DOC-B-ARQ-05.

The Module B contract inventory is still PENDING REVIEW. It currently publishes PEO on
`mp.b.persona.v1`, so set `AUL_TOPIC_PERSONA=mp.b.persona.v1` (and the matching group) when
consuming that installation. The Avro files in `libs/contracts/avro` describe the payloads; the
common CloudEvents envelope and its binary encoding belong to MPC-133/MPC-135.

## Event consumers and projections

Each consumed topic has one consumer with a stable name (`aul.persona`, `aul.matricula`,
`aul.paralelo`, `aul.distributivo`, `aul.periodo`, `aul.horario`). Every consumer:

1. Inserts `(event_id, consumidor, procesado_en)` into `aul.inbox`. A duplicate event is a no-op,
   so a redelivery never creates a second row.
2. Writes a local projection in the same transaction: `persona_local`,
   `estudiante_paralelo_local`, `docente_aula`, `periodo_local`, `paralelo_local`,
   `representante_estudiante` and `horario_local`.
3. Tolerates out-of-order events: a person keeps the highest `version`, an enrollment keeps the
   newest `ocurrido_en` per student and section, and a schedule keeps its newest version.

Projections store only what a classroom shows: identifiers, state and a short display name. No
identification, contact or other personal data of minors is copied.

An enrollment that arrives before its classroom is stored and applied automatically when the
distributivo creates the classroom. Every projection log line carries `eventId` and
`correlationId`.

### Replay

`aul-replay` is an Actuator endpoint that re-reads an inclusive offset range of one partition with
a private consumer (it never touches the live group offsets) and feeds it through the normal
consumers. It is disabled by default:

```bash
AUL_REPLAY_ENABLED=true
curl -X POST 'http://localhost:8080/actuator/aul-replay/persona/0?desde=0&hasta=99'
```

Because the inbox is idempotent, replaying the same range twice leaves the same state with zero
duplicates.

## Structure

```text
ec.edu.mentora.classroom/
├── ClassroomApplication.java
├── ConfiguracionBeans.java
├── domain/                  entities, value objects, domain services and errors
├── application/             use cases
│   └── port/
│       ├── in/              input ports and commands
│       └── out/             output ports
├── infrastructure/          output adapters
│   ├── outbox/              transactional outbox and its relay
│   ├── persistence/aul/     jOOQ adapters of the schema
│   └── security/            JWT actor provider and the stateless filter chain
└── interfaces/              input adapters
    ├── events/              event consumers
    └── rest/                REST controllers of the module facade
```

## Build

```bash
./gradlew :services:classroom-service:build
./gradlew :services:classroom-service:test
./gradlew :services:classroom-service:integrationTest   # needs Docker (Testcontainers)
```

## Data

The service owns the `aul` schema: classrooms, members, units, announcements, calendar and
classroom activities, the hourly activity aggregate, video-call links, the outbox/inbox tables,
the API idempotency ledger, the relay routing tables and the local projections fed by Module A/B
events. Flyway migrates it (`V1__aul.sql`, `V2__aul_proyecciones.sql`, `V3__aul_api.sql`,
`V4__aul_contenido.sql`) and every business table has forced row-level security by institution. The
hourly aggregate carries counters only: no text, IP address, device or student identifier. The
complete model, its indexes, the rollback scripts, the jOOQ regeneration command and the acceptance
tests are described in [docs/aul-data-model.md](docs/aul-data-model.md).

```bash
./gradlew :services:classroom-service:generateJooq   # after changing a migration
```

New projection tables are queried with plain jOOQ SQL in
`infrastructure/persistence/aul`, so the build does not need the generated classes to include
them; rerun `generateJooq` when the schema stabilises.

## Contracts

The REST contract is `libs/contracts/openapi/classroom-service.yaml`; the generated server
interfaces and DTOs are the only hand-free part of the `interfaces/rest` adapter. Event payloads
are documented in `docs/aul-data-model.md` and the Module C event contracts. The service never
publishes directly to Kafka: it writes to the transactional outbox in the same transaction as the
business change, and the relay publishes the committed rows.

## Owner

Module C team.
