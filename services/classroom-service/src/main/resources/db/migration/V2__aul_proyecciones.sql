-- AUL local projections fed by the Module A/B events (MPC-420, T-S1-02).
--
-- The classroom owns its data; the projections are copies of the minimum data it needs to show a
-- classroom and its student list. They never become a second source of truth: Module B keeps the
-- people, the enrollment and the academic structure, and this schema only records what arrived.
--
-- Out-of-order tolerance is explicit: persona updates keep the highest version, enrollment changes
-- keep the newest ocurrido_en per (student, section), and a period or schedule keeps its newest
-- version. The inbox (V1) makes a redelivery a no-op.

-- Visible name of a member. Only the short display name the classroom needs, never identification
-- or contact data.
ALTER TABLE aul.miembro_aula
    ADD COLUMN nombre_visible text;

ALTER TABLE aul.miembro_aula
    ADD CONSTRAINT ck_miembro_aula_nombre
    CHECK (nombre_visible IS NULL OR btrim(nombre_visible) <> '');

-- Local copy of the minimal person data used by a classroom.
CREATE TABLE aul.persona_local (
    tenant_id       uuid        NOT NULL,
    persona_id      uuid        NOT NULL,
    nombre_visible  text        NOT NULL,
    version         bigint      NOT NULL,
    actualizado_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_persona_local PRIMARY KEY (tenant_id, persona_id),
    CONSTRAINT ck_persona_local_nombre CHECK (btrim(nombre_visible) <> ''),
    CONSTRAINT ck_persona_local_version CHECK (version > 0)
);

COMMENT ON TABLE aul.persona_local IS
    'Minimal display name of a person, projected from PersonaActualizada.';

-- State of one student in one section, projected from MatriculaConfirmada, MatriculaAnulada and
-- TrasladoCompletado. It exists before the classroom: when the distributivo creates the
-- classrooms, the confirmed students are added to them.
CREATE TABLE aul.estudiante_paralelo_local (
    tenant_id      uuid        NOT NULL,
    estudiante_id  uuid        NOT NULL,
    paralelo_id    uuid        NOT NULL,
    estado         text        NOT NULL,
    nombre_visible text,
    ocurrido_en    timestamptz NOT NULL,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_estudiante_paralelo_local
        PRIMARY KEY (tenant_id, estudiante_id, paralelo_id),
    CONSTRAINT ck_estudiante_paralelo_local_estado
        CHECK (estado IN ('CONFIRMADA', 'ANULADA')),
    CONSTRAINT ck_estudiante_paralelo_local_nombre
        CHECK (nombre_visible IS NULL OR btrim(nombre_visible) <> '')
);

COMMENT ON TABLE aul.estudiante_paralelo_local IS
    'Enrollment state per student and section; the newest event wins.';

-- Teacher of a classroom. Exactly one active titular per classroom, enforced by a partial unique
-- index; a replacement demotes the previous one in the same transaction.
CREATE TABLE aul.docente_aula (
    tenant_id   uuid        NOT NULL,
    aula_id     uuid        NOT NULL,
    docente_id  uuid        NOT NULL,
    titular     boolean     NOT NULL DEFAULT false,
    asignado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_docente_aula PRIMARY KEY (tenant_id, aula_id, docente_id),
    CONSTRAINT fk_docente_aula_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uq_docente_aula_titular
    ON aul.docente_aula (tenant_id, aula_id)
    WHERE titular;

CREATE INDEX ix_docente_aula_docente ON aul.docente_aula (tenant_id, docente_id);

-- Local academic period. A closed period turns its classrooms read-only (ARCHIVADA).
CREATE TABLE aul.periodo_local (
    tenant_id      uuid        NOT NULL,
    periodo_id     uuid        NOT NULL,
    anio_id        uuid        NOT NULL,
    anio_lectivo   smallint    NOT NULL,
    -- A close event carries no type; an open event fills it.
    tipo           text,
    inicia_en      date,
    termina_en     date,
    estado         text        NOT NULL,
    ocurrido_en    timestamptz NOT NULL,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_periodo_local PRIMARY KEY (tenant_id, periodo_id),
    CONSTRAINT ck_periodo_local_estado CHECK (estado IN ('ABIERTO', 'CERRADO')),
    CONSTRAINT ck_periodo_local_tipo CHECK (tipo IS NULL OR btrim(tipo) <> ''),
    CONSTRAINT ck_periodo_local_anio CHECK (anio_lectivo BETWEEN 2000 AND 2100),
    CONSTRAINT ck_periodo_local_fechas CHECK (
        inicia_en IS NULL OR termina_en IS NULL OR termina_en >= inicia_en
    )
);

CREATE INDEX ix_periodo_local_anio ON aul.periodo_local (tenant_id, anio_id);

-- Section (paralelo) of the school year. It names the classrooms created by the distributivo.
CREATE TABLE aul.paralelo_local (
    tenant_id      uuid        NOT NULL,
    paralelo_id    uuid        NOT NULL,
    anio_id        uuid        NOT NULL,
    anio_lectivo   smallint    NOT NULL,
    nombre         text        NOT NULL,
    tutor_id       uuid,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_paralelo_local PRIMARY KEY (tenant_id, paralelo_id),
    CONSTRAINT ck_paralelo_local_anio CHECK (anio_lectivo BETWEEN 2000 AND 2100),
    CONSTRAINT ck_paralelo_local_nombre CHECK (btrim(nombre) <> '')
);

-- Representative link of a student. The classroom uses it to decide who may see the student's
-- classroom; it is not a second copy of the people data.
CREATE TABLE aul.representante_estudiante (
    tenant_id        uuid        NOT NULL,
    vinculo_id       uuid        NOT NULL,
    representante_id uuid        NOT NULL,
    estudiante_id    uuid        NOT NULL,
    tipo_relacion    text,
    vigente          boolean     NOT NULL DEFAULT true,
    ocurrido_en      timestamptz NOT NULL,
    actualizado_en   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_representante_estudiante PRIMARY KEY (tenant_id, vinculo_id),
    CONSTRAINT ck_representante_estudiante_tipo
        CHECK (tipo_relacion IS NULL OR btrim(tipo_relacion) <> '')
);

CREATE INDEX ix_representante_estudiante_estudiante
    ON aul.representante_estudiante (tenant_id, estudiante_id)
    WHERE vigente;

-- Published schedule of a section, one row per version. It is a projection only; attendance owns
-- the sessions that derive from it.
CREATE TABLE aul.horario_local (
    tenant_id      uuid        NOT NULL,
    paralelo_id    uuid        NOT NULL,
    version        integer     NOT NULL,
    bloques        jsonb       NOT NULL,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_horario_local PRIMARY KEY (tenant_id, paralelo_id, version),
    CONSTRAINT ck_horario_local_version CHECK (version > 0),
    CONSTRAINT ck_horario_local_bloques CHECK (jsonb_typeof(bloques) = 'array')
);

-- Row-level security on every new table, including the owner.
ALTER TABLE aul.persona_local ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.persona_local FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.persona_local
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.estudiante_paralelo_local ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.estudiante_paralelo_local FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.estudiante_paralelo_local
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.docente_aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.docente_aula FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.docente_aula
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.periodo_local ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.periodo_local FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.periodo_local
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.paralelo_local ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.paralelo_local FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.paralelo_local
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.representante_estudiante ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.representante_estudiante FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.representante_estudiante
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.horario_local ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.horario_local FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.horario_local
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- The service can use the new tables but cannot create or change them.
GRANT SELECT, INSERT, UPDATE, DELETE ON
    aul.persona_local,
    aul.estudiante_paralelo_local,
    aul.docente_aula,
    aul.periodo_local,
    aul.paralelo_local,
    aul.representante_estudiante,
    aul.horario_local
    TO ${runtimeRole};
