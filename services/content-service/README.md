# content-service (CNT)

## Responsibility

Learning content, its immutable published versions, file references, signed upload links and the
upload/antivirus review saga with quarantine. Files are owned by `file-service` and stored in S3 or
LocalStack; CNT keeps references and saga metadata only and never downloads, moves, renders or
stores bytes, object keys or physical paths.

It does not do: Publishing assignments, grading, real antivirus analysis or byte storage, or the
student PWA.

## Module C position

- Code: CNT
- Level: 1
- Implementation order: 3
- Database: contenido_db (db-cnt), schema `cnt`

## Published topics

| Topic | Events |
| --- | --- |
| `mp.cnt.contenido.v1` | ContenidoPublicado, ContenidoVersionado, ContenidoEnCuarentena |
| `mp.fil.cmd.v1` | CMD-FIL-AnalizarArchivo (outbox command sent to file-service to request the first, retried or reprocessed analysis) |

## Consumed topics

| Topic (default) | Purpose |
| --- | --- |
| `mp.aul.unidad.v1` | Projects the published units that own content. |
| `mp.aul.aula.v1` | Projects the classroom and its titular teacher for ownership checks, and its closure (`AulaCreada`, `AulaCerrada`). A closed classroom rejects content changes until reopened. |
| `mp.fil.archivo.v1` | Confirms file uploads and delivers antivirus verdicts; releases, quarantines or removes file references and moves their contents to `EN_CUARENTENA` when blocked. |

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
| `POST` | `/v1/contenidos/{contenidoId}/enlace-de-subida` | The titular teacher of a file content (`ARCHIVO`). Returns a single-use presigned `PUT` link and its saga. |
| `GET` | `/v1/contenidos/sagas/pendientes` | A `DOCENTE`: reconciliation report of open upload sagas of owned contents. |
| `POST` | `/v1/contenidos/sagas/{sagaId}/reprocesar` | The titular teacher of the saga content; sends another analysis request for an unjudged file (`EN_ANALISIS`). |

Content types are `TEXTO`, `ENLACE` and `ARCHIVO`. Every content starts in `BORRADOR` and publishing
moves it through revision to `PUBLICADO`. `PATCH` edits only the working copy: a published version
is never modified, and each publication appends a new immutable version with the next sequential
number and a SHA-256 `hashContenido` (emitting `ContenidoPublicado` for the first version and
`ContenidoVersionado` afterwards). The optional body of `POST .../versiones` overrides the working
copy snapshot that is published.

Only the owning classroom teacher (resolved through the `mp.aul.aula.v1` projection) creates,
edits, publishes or versions content. A classroom closed through `AulaCerrada` (`ARCHIVADA`)
rejects new contents, edits, upload links, publication and versioning with `409
CNT-AULA-CERRADA`, including the automatic publication triggered by a clean antivirus verdict;
existing contents and their version history remain readable. Students, representatives,
non-owning teachers and administrators only see `PUBLICADO` contents whose file reference is
released; `BORRADOR` and `EN_CUARENTENA` contents are hidden from them with `404` so their
existence does not leak.

Errors follow RFC 9457 (`application/problem+json`) with a stable `code`:

- `409 ARCHIVO_EN_CUARENTENA`: a file is quarantined, rejected, removed or not yet released by the
  antivirus; publication is blocked and the content stays hidden.
- `412 VERSION_DESACTUALIZADA`: `If-Match` (quoted ETag or plain number) does not match the current
  content version.
- `404 CNT-404`: content missing or hidden from the actor.
- `409 CNT-VERSION-CONFLICTO`: the version history is inconsistent.
- `409 CNT-AULA-CERRADA`: the classroom is closed (`ARCHIVADA`); content changes are rejected
  while reads remain allowed.
- `400 CNT-IDEMPOTENCIA` / `CNT-IF-MATCH`: invalid `Idempotency-Key` / `If-Match` header.

A repeated `Idempotency-Key` returns the original content (`200` instead of `201`) or the original
published version. Keys are scoped by actor and operation, and a replay is answered before applying
`If-Match`, so retries of a committed publication remain idempotent even with a stale header.

### Signed upload and antivirus saga

`POST /v1/contenidos/{contenidoId}/enlace-de-subida` validates the content (`ARCHIVO`), ownership,
the MIME allow list and the declared size and SHA-256 hash before any link is signed. It registers a
pending file reference and a saga in `ENLACE_EMITIDO`, then returns a presigned S3/LocalStack `PUT`
URL bound to the expected object (key derived server-side as
`instituciones/{tenant}/contenidos/{contenido}/archivos/{archivo}`), content type, content length
and `If-None-Match: *`, valid until `expiraEn` (`[creadaEn, enlaceExpiraEn)`). The URL is
single-use: reissuing before confirmation replaces the parameters and extends the deadline. The
client uploads the bytes directly to S3; CNT never downloads, moves or renders them and never
stores the object key.

`EVT-FIL-ArchivoSubido` without a verdict (`estadoRevision` empty, `PENDIENTE`, `EN_ANALISIS` or
`EN_REVISION`) confirms the upload: the saga moves to `EN_ANALISIS`, records the first attempt and
the verdict deadline, and the outbox emits `CMD-FIL-AnalizarArchivo` on `mp.fil.cmd.v1` for attempt
1. A verdict with `LIMPIO`/`DISPONIBLE` publishes the content at most once (first immutable version
and `ContenidoPublicado`) through the shared publication path; a clean verdict without prior
confirmation auto-confirms within the link validity window. `INFECTADO`/`RECHAZADO`/`CUARENTENA`
and `EVT-FIL-ArchivoEliminado` move the saga and content to `EN_CUARENTENA`, record the quarantine
and emit `ContenidoEnCuarentena`; a quarantined or rejected file is never published, even if a
later clean replay arrives.

A missing verdict is handled by `SagaArchivoProgramador` (or `SagaArchivoService.procesarVencimientos`):
at the deadline the first expiry retries the analysis once with a new deadline; a second expiry
quarantines the file as `VEREDICTO_VENCIDO`. An upload confirmed at or after `enlaceExpiraEn` (or
an `ENLACE_EMITIDO` saga reaching its link deadline) is quarantined as `ENLACE_VENCIDO`.
`GET /v1/contenidos/sagas/pendientes` is the reconciliation report of open sagas owned by the
teacher; `POST /v1/contenidos/sagas/{sagaId}/reprocesar` sends another analysis request for an
`EN_ANALISIS` saga and extends its deadline. `mp_archivos_en_cuarentena` is exposed through the
Actuator metrics endpoint.

Deadlines and limits are configured under `cnt.saga.*` (`vigencia-enlace` `PT5M`,
`plazo-veredicto` `PT10M`, `max-reintentos` `1`, `reconciliacion-delay-ms` `60000`) and the S3
target under `cnt.s3.*` (`region`, `endpoint`, `access-key`, `secret-key`, `bucket`) with
environment fallbacks (`CNT_SAGA_*`, `AWS_DEFAULT_REGION`, `S3_ENDPOINT`, `AWS_ACCESS_KEY_ID`,
`AWS_SECRET_ACCESS_KEY`, `S3_BUCKET`). The presigner only signs locally and makes no network call at
startup.

The service publishes only through the transactional outbox in the same transaction as the business
change. `OutboxCntRelay` publishes each pending row to its stored topic (`mp.cnt.contenido.v1` or
`mp.fil.cmd.v1`) as a CloudEvents 1.0 JSON envelope (`specversion`, `id`, `type`, `source`,
`subject`, `tenantid`, `correlationid`, `time`, `datacontenttype` and `data`) and marks it
published; scheduling is disabled by default (`mentora.events.enabled=false`), while the bean is
always present so a drain can run on demand with `OutboxCntRelay.publicarAhora()`. The `data` object
carries references and timestamps only: `ContenidoPublicado` and `ContenidoVersionado` never include
titles, descriptions, content text, URLs or file bytes, and `ContenidoEnCuarentena` carries only the
content, classroom, file, reason and timestamp.

### Published content cache

Published contents of a classroom are served from Valkey through a read-through cache. The
classroom view uses the key `contenido:{tenantId}:{aulaId}` with a one-hour TTL
(`mentora.cache.contenido-ttl`, `CNT_CACHE_TTL`, default `PT1H`), and a small pointer
`contenido:{tenantId}:{contenidoId}:aula` routes `GET /v1/contenidos/{contenidoId}` reads to its
cached classroom. Only `PUBLICADO` contents are stored; drafts and `EN_CUARENTENA` contents are
never cached or served from the cache. Filters (`unidadId`, `estado`, `tipo`) and visibility rules
(including released-file checks) are re-applied on every read. An owning teacher asking for the
unfiltered list reads the repository so drafts and quarantined contents remain visible to them.

First publication, a new version, a `PATCH` edit and quarantine invalidate every affected classroom
view after the transaction commits, so a new version is visible to subsequent reads in under a
second. Invalidation is best effort and a Valkey outage degrades to a repository read without
failing the business operation; there is no in-process cache. `CACHE_ENABLED=true` enables the
Valkey adapter (the default is the no-op adapter, and the same flag enables the Redis health
indicator). Micrometer counters `mp_cache_contenido_hits` and `mp_cache_contenido_misses` are
exposed through Actuator to check the repeated-read hit rate.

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
│   ├── cache/               Valkey adapter and no-op adapter of the published content cache
│   ├── persistence/         jOOQ adapters of the cnt schema
│   ├── outbox/              transactional outbox and its relay
│   ├── kafka/               AUL/FIL listeners and JSON envelope parser
│   ├── scheduling/          scheduled saga deadline and outbox jobs
│   ├── storage/             S3/LocalStack presigned PUT signer (no byte access)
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
`saga_archivo`, `saga_archivo_tenant`, `cuarentena`, `unidad_proyectada`, `aula_proyectada`, the
inbox/outbox tables and the API idempotency ledger. Flyway migrates it (`V1__cnt.sql` and
`V2__saga_archivo.sql`, rollbacks `U1__cnt.sql` and `U2__saga_archivo.sql`), every business table has
forced row-level security by institution, and `version_contenido` is append-only through a
database trigger. `saga_archivo_tenant` is the routing table that lets the deadline job iterate
institutions without weakening RLS on `saga_archivo`. Flyway placeholders `${runtimeRole}` and
`${migrationRole}` map to `DB_RUNTIME_ROLE` / `DB_MIGRATION_ROLE` (defaults `svc_app` /
`svc_migrator`). All Module C services share the `modulo_c` database and each owns its schema; AWS
uses `contenido_db`.

## Contracts

The REST contract is `libs/contracts/openapi/content-service.yaml`; the generated server
interfaces and DTOs drive `interfaces/rest`. The event contract is
`libs/contracts/avro/module-c/cnt/mp.cnt.contenido.v1.avsc`, registered in
`libs/contracts/events/module-c-topics.json`. File-service interactions follow `mp.fil.archivo.v1`
(status and verdict events) and `mp.fil.cmd.v1` (`CMD-FIL-AnalizarArchivo` requests), both declared
in the CNT ACL entry of `libs/contracts/events/module-c-service-topics.json`. The service never
publishes directly to Kafka.

## Owner

Module C team.
