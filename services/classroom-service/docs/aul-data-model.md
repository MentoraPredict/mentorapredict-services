# AUL data model (MPC-419, T-S1-01 / MPC-420, T-S1-02 / MPC-421, T-S1-03 / MPC-422, T-S1-04)

The classroom service owns the `aul` schema of the Module C PostgreSQL database. This document is
the reference for the schema, its isolation rules, its indexes and the way it is migrated and
regenerated.

## Scope

Included:

- Tables `aula`, `miembro_aula`, `unidad`, `anuncio`, `actividad_calendario`, `actividad_aula`,
  `actividad_hora`, `enlace_videollamada`, `outbox`, `inbox`, `idempotencia`, `outbox_tenant` and
  `actividad_tenant`.
- Local projections fed by Module A/B events: `persona_local`, `estudiante_paralelo_local`,
  `docente_aula`, `periodo_local`, `paralelo_local`, `representante_estudiante` and
  `horario_local`.
- Keys, foreign keys, check constraints, unique constraints, indexes and row-level security.
- Flyway migrations (`V1__aul.sql`, `V2__aul_proyecciones.sql`, `V3__aul_api.sql`,
  `V4__aul_contenido.sql`), explicit rollback scripts, jOOQ classes, local demo seeds, tests and
  this entity-relationship diagram.

Not included (later stories): content, assignments, grades or attendance.

## Entity-relationship diagram

```mermaid
erDiagram
    AULA ||--o{ MIEMBRO_AULA : "has members"
    AULA ||--o{ UNIDAD : "organises units"
    AULA ||--o{ ANUNCIO : "publishes"
    AULA ||--o{ ACTIVIDAD_CALENDARIO : "schedules"
    AULA ||--o{ ACTIVIDAD_AULA : "proposes"
    AULA ||--o{ ACTIVIDAD_HORA : "aggregates per hour"
    AULA ||--o{ ENLACE_VIDEOLLAMADA : "provides"
    UNIDAD ||--o{ ACTIVIDAD_AULA : "groups"

    AULA {
        uuid tenant_id PK
        uuid id PK
        smallint anio_lectivo
        uuid paralelo_id
        uuid asignatura_id
        uuid docente_id
        text nombre
        text codigo
        text estado
        timestamptz creada_en
        timestamptz actualizada_en
    }
    MIEMBRO_AULA {
        uuid tenant_id PK
        uuid aula_id PK, FK
        uuid usuario_id PK
        text rol
        text estado
        timestamptz unido_en
        timestamptz retirado_en
    }
    UNIDAD {
        uuid tenant_id PK
        uuid id PK
        uuid aula_id FK
        text titulo
        text descripcion
        smallint orden
        date inicia_en
        date termina_en
        timestamptz creada_en
    }
    ANUNCIO {
        uuid tenant_id PK
        uuid id PK
        uuid aula_id FK
        uuid autor_id
        text titulo
        text contenido
        boolean fijado
        timestamptz publicado_en
        timestamptz actualizado_en
    }
    ACTIVIDAD_CALENDARIO {
        uuid tenant_id PK
        uuid id PK
        uuid aula_id FK
        text titulo
        text descripcion
        text tipo
        timestamptz inicio_en
        timestamptz fin_en
        boolean todo_el_dia
        uuid creada_por
    }
    ACTIVIDAD_AULA {
        uuid tenant_id PK
        uuid id PK
        uuid aula_id FK
        uuid unidad_id FK
        text titulo
        text instrucciones
        text tipo
        timestamptz fecha_entrega
        numeric puntaje_maximo
        text estado
    }
    ACTIVIDAD_HORA {
        uuid tenant_id PK
        uuid aula_id PK, FK
        timestamptz hora PK
        integer accesos
        integer entregas_a_tiempo
        integer entregas_tardias
        integer participaciones
        integer minutos_actividad
        timestamptz actualizada_en
        timestamptz publicado_en
    }
    ENLACE_VIDEOLLAMADA {
        uuid tenant_id PK
        uuid id PK
        uuid aula_id FK
        text proveedor
        text url
        uuid creado_por
        timestamptz expira_en
        boolean activo
    }
    OUTBOX {
        uuid id PK
        uuid tenant_id
        text agregado_tipo
        uuid agregado_id
        text evento_tipo
        text topico
        text correlation_id
        jsonb payload
        timestamptz ocurrido_en
        timestamptz publicado_en
        smallint intentos
    }
    INBOX {
        uuid tenant_id PK
        uuid mensaje_id PK
        text consumidor PK
        timestamptz procesado_en
    }
```

`outbox` and `inbox` do not have a foreign key to `aula`: they are technical tables that may carry
events of any aggregate. They keep `tenant_id` and the same RLS policy as the rest.

## API support (MPC-421)

`V3__aul_api.sql` adds three pieces used by the classroom REST API and its relay:

| Object | Purpose |
| --- | --- |
| `outbox.correlation_id` | Follows one request across services; nullable for rows written before this story. |
| `idempotencia (tenant_id, clave, operacion)` | Reserves an `Idempotency-Key` and points at the resource it produced. |
| `outbox_tenant (tenant_id)` | Lists the institutions that have outbox rows so the scheduled relay can set `app.tenant_id` before reading the RLS-protected outbox. |

`idempotencia` has forced RLS and the same institution policy as the rest. `outbox_tenant` stores
identifiers only and deliberately has no RLS: with no tenant in the session the relay could not
discover which institutions to visit. It carries no business data.

The reservation is written in the same transaction as the classroom. A failed request rolls both
back and can be retried with the same key; a committed request returns the stored classroom with
`200` instead of creating a duplicate. The natural key
`(tenant_id, anio_lectivo, paralelo_id, asignatura_id)` remains the second guard.

## Content API support (MPC-422)

`V4__aul_contenido.sql` completes the schema for units, announcements, calendar and hourly
activity:

| Object | Purpose |
| --- | --- |
| `outbox.topico` | Topic the relay sends the row to. Each aggregate keeps its own topic: `mp.aul.aula.v1`, `mp.aul.unidad.v1`, `mp.aul.anuncio.v1` or `mp.aul.actividad.v1`. Existing rows default to the classroom topic. |
| `actividad_hora (tenant_id, aula_id, hora)` | Aggregate counters of one classroom in one UTC hour. The batch publishes only closed hours; a broker failure leaves `publicado_en` empty for the next run. |
| `actividad_tenant (tenant_id)` | Institutions with at least one activity bucket. The hourly batch reads it without RLS to know which `app.tenant_id` values it must visit. |

`actividad_hora` stores counters only. It has no text, IP address, device or student identifier,
so an `ActividadRegistrada` event can never be used to follow a minor. The counters are incremented
with an upsert and each event is one classroom/hour pair, not one row per click.
`actividad_tenant` carries identifiers only and deliberately has no RLS, exactly like
`outbox_tenant`.

The writes of a unit, an announcement and a calendar entry reserve their `Idempotency-Key` in
`idempotencia` and, in the same transaction, write the aggregate and its outbox row. They also
invalidate the cached views of the classroom.

The events carry identifiers, counters and short summaries only. They never carry an ACL or a
recipient list: a consumer resolves the classroom permissions through the AUL API, so a change in
the audience rule does not require a new event schema.

## Local projections (MPC-420)

`V2__aul_proyecciones.sql` adds the projections fed by the Module A/B events. They are copies of
the minimum data a classroom shows, never a second source of truth: Module B keeps the people,
the enrollment and the academic structure.

| Table | Fed by | Key and ordering rule |
| --- | --- | --- |
| `persona_local` | `PersonaActualizada` | `(tenant_id, persona_id)`; keeps the highest `version`. |
| `estudiante_paralelo_local` | `MatriculaConfirmada`, `MatriculaAnulada`, `TrasladoCompletado` | `(tenant_id, estudiante_id, paralelo_id)`; keeps the newest `ocurrido_en`. |
| `docente_aula` | `DistributivoPublicado` | `(tenant_id, aula_id, docente_id)`; one active titular per classroom. |
| `periodo_local` | `PeriodoAbierto`, `PeriodoCerrado` | `(tenant_id, periodo_id)`; opens or archives its classrooms. |
| `paralelo_local` | `ParaleloCreado` | `(tenant_id, paralelo_id)`; names the classrooms of the section. |
| `representante_estudiante` | `VinculoRepresentanteCreado`, `VinculoRepresentanteRevocado` | `(tenant_id, vinculo_id)`; `vigente` follows the newest link event. |
| `horario_local` | `HorarioPublicado` | `(tenant_id, paralelo_id, version)`; one row per published version. |

`miembro_aula` also gains `nombre_visible`: the short display name the classroom needs, never
identification or contact data. `estudiante_paralelo_local` exists before the classroom, so an
enrollment that arrives first is applied automatically when the distributivo creates the
classrooms.

The inbox in `V1__aul.sql` makes every consumer idempotent: `(tenant_id, mensaje_id, consumidor)`
is the primary key, and the projection writes share the transaction that inserts the row. The
`aul-replay` Actuator endpoint re-reads an offset range through the same consumers, so a replay
never duplicates state.

## Main constraints

| Constraint | Purpose |
| --- | --- |
| `pk_aula (tenant_id, id)` | Every child row references a classroom with the same tenant. |
| `uq_aula_paralelo_asignatura (tenant_id, anio_lectivo, paralelo_id, asignatura_id)` | One classroom per subject, section and school year inside an institution. |
| `uq_aula_codigo (tenant_id, codigo)` | Human-readable classroom code, unique per institution. |
| `uq_unidad_aula_orden (tenant_id, aula_id, orden)` | Units are ordered and cannot repeat a position. |
| `fk_actividad_aula_unidad (tenant_id, aula_id, unidad_id)` | An activity can only point to a unit of its own classroom. |
| `ck_actividad_calendario_fechas` | A calendar entry never ends before it starts. |
| `ck_miembro_aula_retiro` | A removed membership always has its removal time. |
| `pk_actividad_hora (tenant_id, aula_id, hora)` | One aggregate per classroom and hour, with the hour truncated to its start. |
| `ck_actividad_hora_*` | Every activity counter is non-negative. |

The foreign keys are composite `(tenant_id, …)`, so a row can never reference an aggregate of a
different institution even if the application makes a mistake.

## Row-level security

Eighteen tables enable and **force** row-level security (`outbox_tenant` and `actividad_tenant`
are the exceptions, as explained above):

```sql
ALTER TABLE aul.aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.aula FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.aula
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
```

- `svc_app` owns nothing and has `NOBYPASSRLS`; it can only read and write its own institution.
- `FORCE` applies the policy to the owner (`svc_migrator`) too, including seeds.
- The service sets the tenant in every transaction:
  `select set_config('app.tenant_id', '<uuid>', true)`.
- With no `app.tenant_id` the policy compares against `NULL`: zero rows and no inserts.

## Indexes for classroom queries

Every child table has an index that starts with `(tenant_id, aula_id)` because the RLS policy
always filters by tenant:

| Index | Table |
| --- | --- |
| `ix_anuncio_aula (tenant_id, aula_id, publicado_en DESC)` | `anuncio` |
| `ix_unidad_aula (tenant_id, aula_id, orden)` | `unidad` |
| `ix_miembro_aula_aula (tenant_id, aula_id, rol)` | `miembro_aula` |
| `ix_actividad_calendario_aula (tenant_id, aula_id, inicio_en)` | `actividad_calendario` |
| `ix_actividad_aula_aula (tenant_id, aula_id, fecha_entrega)` | `actividad_aula` |
| `ix_actividad_hora_aula (tenant_id, aula_id, hora DESC)` | `actividad_hora` |
| `ix_actividad_hora_pendientes (tenant_id, hora) WHERE publicado_en IS NULL` | `actividad_hora`, hourly batch |
| `ix_outbox_topico (tenant_id, topico) WHERE publicado_en IS NULL` | `outbox`, relay routing |
| `ix_enlace_videollamada_aula (tenant_id, aula_id)` | `enlace_videollamada` |
| `ix_docente_aula_docente (tenant_id, docente_id)` | `docente_aula` |
| `ix_periodo_local_anio (tenant_id, anio_id)` | `periodo_local` |
| `ix_representante_estudiante_estudiante (tenant_id, estudiante_id) WHERE vigente` | `representante_estudiante` |

`AulPostgresIT` loads 10,000 announcements, runs `ANALYZE` and checks the JSON plan of
`where aula_id = ?`: it must contain an index and no `Seq Scan`.

## Migration and rollback

| Step | Command |
| --- | --- |
| Apply | `./gradlew :services:classroom-service:bootRun` (Flyway runs on startup) or `flyway migrate` with `DB_MIGRATION_*`. |
| Rollback V4 | `psql "$DB_MIGRATION_URL" -U svc_migrator -f services/classroom-service/src/main/resources/db/rollback/U4__aul_contenido.sql` |
| Rollback V3 | `psql "$DB_MIGRATION_URL" -U svc_migrator -f services/classroom-service/src/main/resources/db/rollback/U3__aul_api.sql` |
| Rollback V2 | `psql "$DB_MIGRATION_URL" -U svc_migrator -f services/classroom-service/src/main/resources/db/rollback/U2__aul_proyecciones.sql` |
| Rollback V1 | `psql "$DB_MIGRATION_URL" -U svc_migrator -f services/classroom-service/src/main/resources/db/rollback/U1__aul.sql` |
| Re-apply | Run the service again; Flyway recreates the schema because its history table lived in `aul`. |

`V1__aul.sql`, `V2__aul_proyecciones.sql`, `V3__aul_api.sql` and `V4__aul_contenido.sql` are
applied by `svc_migrator`; they create the schema, enable RLS and grant table privileges to
`svc_app`. `U1__aul.sql`, `U2__aul_proyecciones.sql`, `U3__aul_api.sql` and `U4__aul_contenido.sql`
are not in a Flyway location: a startup must never run them. `U4` removes only the content
additions; the classroom, membership, outbox and inbox data of V1–V3 stay in place, so roll it back
only together with a compatible service build. Flyway Community has no undo migrations, so the
rollback is explicit and manual.

The local Module C database creates `svc_migrator`/`svc_app` in
`infra/local/sample-postgres/01-roles.sql`; `infra/local/modulo-c/db-init.sql` grants
`CREATE ON DATABASE modulo_c` so Flyway can create the `aul` schema. On an existing volume, run
that grant once by hand.

## jOOQ generation

The generated classes are committed under `src/jooq/java`, so a normal build does not need a
database or Docker:

```bash
./gradlew :services:classroom-service:generateJooq
```

The task starts PostgreSQL 16 with Testcontainers, applies the Flyway migrations with `svc_migrator`
and runs jOOQ 3.21 into
`ec.edu.mentora.classroom.infrastructure.persistence.jooq`. Run it only after changing a
migration, and commit the result. Generated sources are excluded from Spotless, Checkstyle,
SpotBugs and Error Prone. The MPC-420 projection adapters and the MPC-422 hourly activity adapter
use plain jOOQ SQL, so they compile before the generated classes include the new tables; rerun
`generateJooq` when the schema stabilises.

## Demo seeds

`src/main/resources/db/seed/R__aul_demo_data.sql` creates two classrooms, one teacher, two
students, one unit, one announcement, one calendar entry, one activity, one video-call link and
the matching projection rows (with short display names) for the demo tenant
`0190f2b4-0000-7000-8000-000000000001`. It is repeatable (`ON CONFLICT DO NOTHING`) and only
active with the `dev` profile: `application-dev.yml` adds `classpath:db/seed` to the Flyway
locations. It contains no real people.

## Tests

```bash
./gradlew :services:classroom-service:test
./gradlew :services:classroom-service:integrationTest   # needs Docker
```

`AulPostgresIT` covers the acceptance criteria:

| Test | Criterion |
| --- | --- |
| `migratesACleanDatabase` | `flyway migrate` works on an empty PostgreSQL 16, creates the schema, the twenty tables and the eighteen policies. |
| `uniquenessBlocksADuplicateClassroom` | `(tenant_id, anio_lectivo, paralelo_id, asignatura_id)` rejects duplicates. |
| `rowLevelSecurityHidesAnotherTenant` | Another tenant reads zero rows and cannot insert foreign rows. |
| `queriesByAulaIdUseAnIndexWithoutSequentialScan` | The `aula_id` plan uses an index and has no sequential scan. |
| `repositoryWritesAndReadsOnlyTheCurrentTenant` | The jOOQ repository round-trips a classroom and hides it from another tenant. |
| `demoSeedIsIdempotentAndStaysInItsTenant` | The demo seed runs twice without error or duplicates and is only visible to its own tenant. |
| `rollbackLeavesTheSchemaAsItWas` | The explicit rollback removes the schema and Flyway can migrate it again. |

`AulEventosIT` covers the MPC-420 acceptance criteria against the real RLS policies:

| Test | Criterion |
| --- | --- |
| `aDuplicatePersonEventCreatesNoSecondRow` | A redelivered event is a no-op in the inbox and creates no second projection row. |
| `anEnrollmentThatArrivesBeforeItsClassroomIsAppliedWhenItExists` | An enrollment stored before its classroom is applied once the distributivo creates it; a distributivo with three subjects creates three classrooms with their titular teacher. |
| `aCancelledEnrollmentLeavesTheStudentList` | A cancelled enrollment removes the student from the active list. |
| `aTransferRemovesTheStudentFromTheOldSectionAndAddsItToTheNewOne` | A transfer leaves the old section and joins the new one. |
| `aLateCancellationNeverUndoesANewerConfirmation` | Out-of-order enrollment events keep the newest state. |
| `aPeriodOpensAndClosesItsClassroomsAndAScheduleKeepsItsVersions` | The period opens/archives its classrooms and a schedule keeps its newest version. |
| `aRevokedRepresentativeLinkStopsBeingCurrent` | A revoked link stops being current without duplicating the row. |

`AulApiIT` covers the MPC-421 acceptance criteria against PostgreSQL and the real security filter
chain. Requests carry a Module A style JWT (`sub`, `tid`, `roles`):

| Test | Criterion |
| --- | --- |
| `creationIsIdempotentByKeyAndByNaturalKey` | The same key and the same natural key return one classroom with `200`; a new one returns `201`. |
| `closedClassroomsRejectWritesAndKeepServingReads` | A closed classroom keeps reads and answers `409` to enrollment, withdrawal and a second closure. |
| `aStudentCanBeWithdrawnAndEnrolledAgain` | Enrollment, withdrawal and re-enrollment keep one row and the right state. |
| `onlyTheTitularTeacherOrAnAdministratorCanWrite` | Another teacher gets `403`; an administrator succeeds; a student gets `403`. |
| `anotherInstitutionCannotSeeTheClassroom` | The classroom is `404` and the list is empty for another institution. |
| `theRelayPublishesEveryPendingEventAndDrainsTheOutbox` | The relay publishes `AulaCreada`, `EstudianteMatriculado` and `AulaCerrada` and leaves zero pending rows. |

`AulContenidoIT` covers the MPC-422 acceptance criteria:

| Test | Criterion |
| --- | --- |
| `publishingAUnitIsIdempotentInvalidatesTheCacheAndRoutesToTheUnitTopic` | The same key returns one unit (`201` then `200`), the cache is invalidated and the outbox row goes to `mp.aul.unidad.v1`. |
| `announcementsAreReadableOnlyByClassroomMembersAndRouteToTheirTopic` | A member reads the announcement, an unrelated person gets `403`, and the event goes to `mp.aul.anuncio.v1`. |
| `activityIsAggregatedAndTheBatchPublishesOneEventPerClassroomAndHour` | Two registrations add up in one bucket, the batch publishes exactly one `ActividadRegistrada` for the closed hour, and the payload carries no student identifier. |

`AulReplayIT` replays one hundred events twice through `aul-replay` and asserts the same state
with zero duplicates.
