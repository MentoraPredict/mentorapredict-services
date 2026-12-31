# assignment-service (ASG)

## Responsibility

Assignments of a classroom with their optional rubric and controlled publication. Due dates are
stored in UTC and interpreted, displayed and evaluated in the institution time zone
(`America/Guayaquil` by default) with the server clock. Drafts are never visible to students and
only the titular teacher of the classroom can create, edit or publish assignments.

It does not do: submissions, file attachments or grading (`MPC-429`/`MPC-430`), nor the official
grade of the period or its closing.

## Module C position

- Code: ASG
- Level: 1
- Implementation order: 4
- Database: tareas_db (db-asg), schema `asg`

## Published topics

| Topic | Events |
| --- | --- |
| `mp.asg.tarea.v1` | `TareaPublicada` |
| `mp.asg.entrega.v1` | `EntregaRecibida`, `EntregaCalificada`, `EntregaDevuelta` (submissions, later story) |

`TareaPublicada` is written to the transactional outbox in the same transaction that publishes the
assignment. Its payload carries references and dates only (`tareaId`, `aulaId`, optional `unidadId`,
`puntajeMaximo`, `venceEn`, `publicadaEn`, `permiteEntregaTardia`); it never includes the full
statement or the rubric text. The partition key is `aulaId`, never the tenant.

## Consumed topics

| Topic (default) | Purpose |
| --- | --- |
| `mp.aul.aula.v1` | Projects the classroom and its titular teacher (`AulaCreada`) for ownership checks, and its closure (`AulaCerrada`). A closed classroom rejects assignment changes. |
| `mp.aul.unidad.v1` | Projects the published units of each classroom (`UnidadPublicada`). |
| `mp.fil.archivo.v1` | Reserved for the verdict of files attached to a submission (later story). |

Topic and group names are configuration (`asg.eventos.topicos.*`, `asg.eventos.grupos.*`). Every
consumed event is deduplicated by envelope id through `asg.evento_procesado`. Until the shared
CloudEvents/Avro envelope (MPC-133/MPC-135) is wired, listeners accept the JSON representation
parsed by `AnalizadorEventosAsg`.

## REST API

The controllers are generated from the internal composition fragment
`libs/contracts/openapi/assignment-service.yaml` (OpenAPI 3.1) and served under `/v1`.
`classroom-service` remains the single public REST facade of Module C; this service is an internal
composition target and must not be exposed as a second public API or with Swagger UI. Every route
requires a Module A bearer token; the actor, institution and roles come from the `sub`, `tid` and
`roles` claims, and the route permissions are `asg:tarea:leer` / `asg:tarea:escribir`.

| Method | Path | Who can call it |
| --- | --- | --- |
| `GET` | `/v1/aulas/{aulaId}/tareas?unidadId=&estado=` | Any authenticated actor, filtered by visibility. The titular teacher sees drafts and published assignments; every other actor only sees `PUBLICADA`. |
| `POST` | `/v1/aulas/{aulaId}/tareas` | The titular teacher of the classroom. Publishes immediately unless `borrador` is true. Optional `Idempotency-Key`. |
| `GET` | `/v1/tareas/{tareaId}` | Any actor allowed to see the assignment; hidden drafts answer `404`. |
| `PATCH` | `/v1/tareas/{tareaId}` | The titular teacher; requires `If-Match` with the current version. Partial update. |
| `POST` | `/v1/tareas/{tareaId}/publicacion` | The titular teacher; requires `If-Match`; publishes a draft and emits `TareaPublicada`. Optional `Idempotency-Key`. |

Creation answers `201` with the assignment (or `200` when an `Idempotency-Key` replay returns the
original one) and sets the `ETag` to the current version. `PATCH` and publication answer `200` with
the new `ETag`; `If-Match` accepts a quoted ETag or a plain version number. The rubric is optional
and its criteria must add up to exactly `100.00` percent, otherwise the request is rejected with a
clear `400` message. A draft rubric can be replaced; once the assignment is `PUBLICADA` any attempt
to change it answers `409 ASG-RUBRICA-PUBLICADA`. A repeated `Idempotency-Key` is scoped by actor
and operation and returns the original assignment before applying ownership or `If-Match` checks.

### Institution time zone

`venceEn` is an ISO-8601 timestamp with offset; the service normalizes and stores it in UTC
(`timestamptz`). Every response also carries `venceEnInstitucion` (same instant displayed in the
institution time zone), `zonaHorariaInstitucion` and `vencida`, evaluated with the server clock at
or after the due date. The zone is configured with `mentora.assignment.institution-time-zone`
(`ASG_INSTITUTION_TIME_ZONE`, default `America/Guayaquil`).

### Errors

Errors follow RFC 9457 (`application/problem+json`) with a stable `code` and the correlation id
when present:

- `400 ASG-VALIDACION`: invalid body or domain validation (including a rubric that does not add up
  to 100 percent).
- `400 ASG-UNIDAD-NO-DISPONIBLE` / `ASG-UNIDAD-AULA`: the optional unit is not published or does
  not belong to the requested classroom.
- `400 ASG-IDEMPOTENCIA`: invalid `Idempotency-Key` (empty or longer than 100 characters).
- `403 ASG-PROHIBIDO`: the actor is not the titular teacher of the classroom.
- `404 ASG-AULA-NO-ENCONTRADA`: the classroom projection does not exist.
- `404 ASG-TAREA-NO-ENCONTRADA`: the assignment does not exist or is hidden from the actor (drafts
  of another classroom answer `404` so their existence does not leak).
- `409 ASG-AULA-CERRADA`: the classroom is closed (`ARCHIVADA`); creating, editing or publishing
  assignments is rejected while reads remain allowed.
- `409 ASG-RUBRICA-PUBLICADA`: a published rubric can no longer change.
- `409 ASG-TAREA-YA-PUBLICADA`: the assignment was already published.
- `412 ASG-VERSION-DESACTUALIZADA`: `If-Match` does not match the current version.

### Events and outbox

`OutboxAsgRelay` publishes each pending row of `asg.outbox` to its stored topic
(`mp.asg.tarea.v1`) with `aulaId` as the Kafka key, as a CloudEvents 1.0 JSON envelope
(`specversion`, `id`, `type`, `source`, `subject`, `tenantid`, `correlationid`, `time`,
`datacontenttype`, `data`). It claims rows with `for update skip locked`, records the publication
time in the same transaction and keeps the failure count and last error when Kafka rejects a
send. Scheduling is disabled by default (`mentora.events.enabled=false`); the bean is always
present so a drain can run on demand with `OutboxAsgRelay.publicarAhora()`.

## Structure

```text
ec.edu.mentora.assignment/
├── AssignmentApplication.java
├── ConfiguracionBeans.java
├── domain/                  Tarea, Rubrica, CriterioRubrica, institution time zone, projections
├── application/             use cases, access rules, event builder and projection processor
│   └── port/
│       ├── in/
│       └── out/             repositories, outbox, actor and time-zone ports
├── infrastructure/
│   ├── kafka/               AUL listeners and JSON envelope parser
│   ├── outbox/              transactional outbox adapter, relay and scheduling
│   ├── persistence/         jOOQ adapters of the asg schema
│   ├── security/            JWT actor provider, filter chain and correlation id filter
│   └── time/                configured institution time zone
└── interfaces/
    └── rest/                generated OpenAPI controller, mapper and problem handler
```

## Build

```bash
./gradlew :services:assignment-service:build
./gradlew :services:assignment-service:test
./gradlew :services:assignment-service:check
```

## Data

The service owns the `asg` schema: `tarea`, `rubrica`, `criterio_rubrica`, `aula_proyeccion`,
`unidad_proyeccion`, `outbox`, `outbox_tenant`, `idempotencia` and `evento_procesado`. Flyway
migrates it (`V1__asg.sql`, rollback `U1__asg.sql`). Every tenant table has forced row-level
security by institution. A deferred constraint trigger rejects at commit any rubric whose criteria
do not add up to 100 percent, and `tarea` enforces the publication invariants (a draft has no
publication timestamp or author; a published assignment has both). `outbox_tenant` holds only
identifiers so the relay can visit every institution without weakening RLS on `outbox`. Flyway
placeholders `${runtimeRole}` and `${migrationRole}` map to `DB_RUNTIME_ROLE` /
`DB_MIGRATION_ROLE` (defaults `svc_app` / `svc_migrator`). All Module C services share the
`modulo_c` database and each owns its schema; AWS uses `tareas_db`.

## Contracts

The REST contract is `libs/contracts/openapi/assignment-service.yaml`; the generated server
interfaces and DTOs drive `interfaces/rest`. The event contract is
`libs/contracts/avro/module-c/asg/mp.asg.tarea.v1.avsc`, registered in
`libs/contracts/events/module-c-topics.json`. The service never publishes directly to Kafka.

## Owner

Module C team.
