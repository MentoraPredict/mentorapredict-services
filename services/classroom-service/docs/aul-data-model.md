# AUL data model (MPC-419, T-S1-01)

The classroom service owns the `aul` schema of the Module C PostgreSQL database. This document is
the reference for the schema, its isolation rules, its indexes and the way it is migrated and
regenerated.

## Scope

Included:

- Tables `aula`, `miembro_aula`, `unidad`, `anuncio`, `actividad_calendario`, `actividad_aula`,
  `enlace_videollamada`, `outbox` and `inbox`.
- Keys, foreign keys, check constraints, unique constraints, indexes and row-level security.
- Flyway migration, explicit rollback script, jOOQ classes, local demo seeds, tests and this
  entity-relationship diagram.

Not included (later stories): REST endpoints (MPC-420), event consumers (MPC-421), content,
assignments, grades or attendance.

## Entity-relationship diagram

```mermaid
erDiagram
    AULA ||--o{ MIEMBRO_AULA : "has members"
    AULA ||--o{ UNIDAD : "organises units"
    AULA ||--o{ ANUNCIO : "publishes"
    AULA ||--o{ ACTIVIDAD_CALENDARIO : "schedules"
    AULA ||--o{ ACTIVIDAD_AULA : "proposes"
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

The foreign keys are composite `(tenant_id, …)`, so a row can never reference an aggregate of a
different institution even if the application makes a mistake.

## Row-level security

All nine tables enable and **force** row-level security:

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
| `ix_enlace_videollamada_aula (tenant_id, aula_id)` | `enlace_videollamada` |

`AulPostgresIT` loads 10,000 announcements, runs `ANALYZE` and checks the JSON plan of
`where aula_id = ?`: it must contain an index and no `Seq Scan`.

## Migration and rollback

| Step | Command |
| --- | --- |
| Apply | `./gradlew :services:classroom-service:bootRun` (Flyway runs on startup) or `flyway migrate` with `DB_MIGRATION_*`. |
| Rollback | `psql "$DB_MIGRATION_URL" -U svc_migrator -f services/classroom-service/src/main/resources/db/rollback/U1__aul.sql` |
| Re-apply | Run the service again; Flyway recreates the schema because its history table lived in `aul`. |

`V1__aul.sql` is applied by `svc_migrator`; it creates the schema, enables RLS and grants table
privileges to `svc_app`. `U1__aul.sql` is not in a Flyway location: a startup must never run it.
Flyway Community has no undo migrations, so the rollback is explicit and manual.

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

The task starts PostgreSQL 16 with Testcontainers, applies `V1__aul.sql` with Flyway and runs jOOQ
3.21 into `ec.edu.mentora.classroom.infrastructure.persistence.jooq`. Run it only after changing
the migration, and commit the result. Generated sources are excluded from Spotless, Checkstyle,
SpotBugs and Error Prone.

## Demo seeds

`src/main/resources/db/seed/R__aul_demo_data.sql` creates two classrooms, one teacher, two
students, one unit, one announcement, one calendar entry, one activity and one video-call link for
the demo tenant `0190f2b4-0000-7000-8000-000000000001`. It is repeatable (`ON CONFLICT DO NOTHING`)
and only active with the `dev` profile: `application-dev.yml` adds `classpath:db/seed` to the
Flyway locations. It contains no real people.

## Tests

```bash
./gradlew :services:classroom-service:test
./gradlew :services:classroom-service:integrationTest   # needs Docker
```

`AulPostgresIT` covers the acceptance criteria:

| Test | Criterion |
| --- | --- |
| `migratesACleanDatabase` | `flyway migrate` works on an empty PostgreSQL 16 and creates the schema. |
| `uniquenessBlocksADuplicateClassroom` | `(tenant_id, anio_lectivo, paralelo_id, asignatura_id)` rejects duplicates. |
| `rowLevelSecurityHidesAnotherTenant` | Another tenant reads zero rows and cannot insert foreign rows. |
| `queriesByAulaIdUseAnIndexWithoutSequentialScan` | The `aula_id` plan uses an index and has no sequential scan. |
| `repositoryWritesAndReadsOnlyTheCurrentTenant` | The jOOQ repository round-trips a classroom and hides it from another tenant. |
| `demoSeedIsIdempotentAndStaysInItsTenant` | The demo seed runs twice without error or duplicates and is only visible to its own tenant. |
| `rollbackLeavesTheSchemaAsItWas` | The explicit rollback removes the schema and Flyway can migrate it again. |
