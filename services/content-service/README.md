# content-service (CNT)

## Responsibility

Learning content, its immutable published versions, file references and quarantine. Files are
owned by `file-service` and stored in S3; CNT keeps references only and never stores bytes, object
keys or physical paths.

It does not do: Publishing assignments, grading, the signed upload link
(`/v1/archivos/enlace`) or the student PWA.

## Module C position

- Code: CNT
- Level: 1
- Implementation order: 3
- Database: contenido_db (db-cnt), schema `cnt`

## Published topics

| Topic | Events |
| --- | --- |
| `mp.cnt.contenido.v1` | ContenidoPublicado, ContenidoVersionado, ContenidoEnCuarentena |

## Consumed topics

| Topic (default) | Purpose |
| --- | --- |
| `mp.aul.unidad.v1` | Projects the published units that own content. |
| `mp.aul.aula.v1` | Projects the classroom and its titular teacher for ownership checks. |
| `mp.fil.archivo.v1` | Releases or quarantines file references; a file that is quarantined, rejected or removed moves its contents to `EN_CUARENTENA`. |

Topic and group names are configuration (`cnt.eventos.topicos.*`, `cnt.eventos.grupos.*`). The
common CloudEvents/Avro envelope belongs to MPC-133/MPC-135; until it is wired, the listeners
accept the JSON representation used by `AnalizadorEventosCnt`. Event payloads carry identifiers and
timestamps only, never content text, file bytes or personal data of students.

## REST API

The controllers are generated from the internal composition fragment
`libs/contracts/openapi/content-service.yaml` (OpenAPI 3.1) and served under `/v1`.
`classroom-service` remains the single public REST facade of Module C; this service is an internal
composition target and must not be exposed as a second public API or with Swagger UI. Every route
requires a Module A bearer token; the actor, institution and roles come from the `sub`, `tid` and
`roles` claims.

| Method | Path | Who can call it |
| --- | --- | --- |
| `GET` | `/v1/contenidos?aulaId=&unidadId=&estado=&tipo=` | Any authenticated actor, filtered by visibility. |
| `POST` | `/v1/contenidos` | The titular teacher of the classroom; requires `Idempotency-Key`. |
| `GET` | `/v1/contenidos/{contenidoId}` | Any actor allowed to see the content; hidden contents answer `404`. |
| `PATCH` | `/v1/contenidos/{contenidoId}` | The titular teacher; requires `If-Match` with the current version. |
| `GET` | `/v1/contenidos/{contenidoId}/versiones` | Any actor allowed to see the content. |
| `POST` | `/v1/contenidos/{contenidoId}/versiones` | The titular teacher; requires `Idempotency-Key` and `If-Match`. |

Content types are `TEXTO`, `ENLACE` and `ARCHIVO`. Every content starts in `BORRADOR` and publishing
moves it through revision to `PUBLICADO`. `PATCH` edits only the working copy: a published version
is never modified, and each publication appends a new immutable version with the next sequential
number and a SHA-256 `hashContenido` (emitting `ContenidoPublicado` for the first version and
`ContenidoVersionado` afterwards). The optional body of `POST .../versiones` overrides the working
copy snapshot that is published.

Only the owning classroom teacher (resolved through the `mp.aul.aula.v1` projection) creates,
edits, publishes or versions content. Students, representatives, non-owning teachers and
administrators only see `PUBLICADO` contents whose file reference is released; `BORRADOR` and
`EN_CUARENTENA` contents are hidden from them with `404` so their existence does not leak.

Errors follow RFC 9457 (`application/problem+json`) with a stable `code`:

- `409 ARCHIVO_EN_CUARENTENA`: a file is quarantined, rejected, removed or not yet released by the
  antivirus; publication is blocked and the content stays hidden.
- `412 VERSION_DESACTUALIZADA`: `If-Match` (quoted ETag or plain number) does not match the current
  content version.
- `404 CNT-404`: content missing or hidden from the actor.
- `409 CNT-VERSION-CONFLICTO`: the version history is inconsistent.
- `400 CNT-IDEMPOTENCIA` / `CNT-IF-MATCH`: invalid `Idempotency-Key` / `If-Match` header.

A repeated `Idempotency-Key` returns the original content (`200` instead of `201`) or the original
published version. Keys are scoped by actor and operation, and a replay is answered before applying
`If-Match`, so retries of a committed publication remain idempotent even with a stale header.

The service publishes only through the transactional outbox in the same transaction as the business
change. `OutboxCntRelay` publishes pending rows to `mp.cnt.contenido.v1` as a CloudEvents-like JSON
envelope and marks them published; scheduling is disabled by default
(`mentora.events.enabled=false`), while the bean is always present so a drain can run on demand
with `OutboxCntRelay.publicarAhora()`.

Every consumed event is deduplicated through `cnt.inbox` by envelope id. The AUL projections keep
the unit-to-classroom relation and the titular teacher; the FIL projection keeps the file state and
metadata. A file revision that is not clean quarantines every content that references it, records
the quarantine history and emits `ContenidoEnCuarentena`.

## Structure

```text
ec.edu.mentora.content/
├── ContentApplication.java
├── ConfiguracionBeans.java
├── domain/                  entities, value objects and domain errors
├── application/             use cases, access rules and event builders
│   └── port/
│       ├── in/              input ports
│       └── out/             output ports and events
├── infrastructure/
│   ├── persistence/         jOOQ adapters of the cnt schema
│   ├── outbox/              transactional outbox and its relay
│   ├── kafka/               AUL/FIL listeners and JSON envelope parser
│   └── security/            JWT actor provider and the stateless filter chain
└── interfaces/              input adapters
    └── rest/                REST controllers, mappers and problem handler
```

## Build

```bash
./gradlew :services:content-service:build
./gradlew :services:content-service:test
./gradlew :services:content-service:check
```

## Data

The service owns the `cnt` schema: `contenido`, `version_contenido`, `referencia_archivo`,
`cuarentena`, `unidad_proyectada`, `aula_proyectada`, the inbox/outbox tables and the API
idempotency ledger. Flyway migrates it (`V1__cnt.sql`, rollback `U1__cnt.sql`), every business
table has forced row-level security by institution, and `version_contenido` is append-only through
a database trigger. Flyway placeholders `${runtimeRole}` and `${migrationRole}` map to
`DB_RUNTIME_ROLE` / `DB_MIGRATION_ROLE` (defaults `svc_app` / `svc_migrator`). All Module C services
share the `modulo_c` database and each owns its schema; AWS uses `contenido_db`.

## Contracts

The REST contract is `libs/contracts/openapi/content-service.yaml`; the generated server
interfaces and DTOs drive `interfaces/rest`. The event contract is
`libs/contracts/avro/module-c/cnt/mp.cnt.contenido.v1.avsc`, registered in
`libs/contracts/events/module-c-topics.json`. The service never publishes directly to Kafka.

## Owner

Module C team.
