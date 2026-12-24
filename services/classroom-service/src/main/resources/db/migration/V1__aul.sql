-- AUL schema: classrooms, their members, units, announcements and activity.
--
-- Every table belongs to one institution (tenant). Row-level security, forced for the table
-- owner too, keeps one institution from reading or writing another institution's rows. The
-- service sets app.tenant_id inside each transaction; the policies compare tenant_id with it.
--
-- The migration runs as ${migrationRole}, which owns the schema. The running service uses ${runtimeRole},
-- which can only use the tables and can never bypass row-level security.

CREATE SCHEMA IF NOT EXISTS aul AUTHORIZATION ${migrationRole};

GRANT USAGE ON SCHEMA aul TO ${runtimeRole};

-- Classroom: one subject taught to one section in one school year.
CREATE TABLE aul.aula (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    anio_lectivo   smallint    NOT NULL,
    paralelo_id    uuid        NOT NULL,
    asignatura_id  uuid        NOT NULL,
    docente_id     uuid        NOT NULL,
    nombre         text        NOT NULL,
    codigo         text        NOT NULL,
    estado         text        NOT NULL DEFAULT 'ACTIVA',
    creada_en      timestamptz NOT NULL DEFAULT now(),
    actualizada_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_aula PRIMARY KEY (tenant_id, id),
    CONSTRAINT uq_aula_paralelo_asignatura
        UNIQUE (tenant_id, anio_lectivo, paralelo_id, asignatura_id),
    CONSTRAINT uq_aula_codigo UNIQUE (tenant_id, codigo),
    CONSTRAINT ck_aula_anio_lectivo CHECK (anio_lectivo BETWEEN 2000 AND 2100),
    CONSTRAINT ck_aula_estado CHECK (estado IN ('ACTIVA', 'ARCHIVADA')),
    CONSTRAINT ck_aula_nombre CHECK (btrim(nombre) <> ''),
    CONSTRAINT ck_aula_codigo CHECK (btrim(codigo) <> '')
);

COMMENT ON TABLE aul.aula IS
    'Classroom of one subject and section in a school year. Unique per institution and year.';

-- Membership of a classroom: one row per person and classroom.
CREATE TABLE aul.miembro_aula (
    tenant_id   uuid        NOT NULL,
    aula_id     uuid        NOT NULL,
    usuario_id  uuid        NOT NULL,
    rol         text        NOT NULL,
    estado      text        NOT NULL DEFAULT 'ACTIVO',
    unido_en    timestamptz NOT NULL DEFAULT now(),
    retirado_en timestamptz,
    CONSTRAINT pk_miembro_aula PRIMARY KEY (tenant_id, aula_id, usuario_id),
    CONSTRAINT fk_miembro_aula_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_miembro_aula_rol CHECK (rol IN ('DOCENTE', 'ESTUDIANTE')),
    CONSTRAINT ck_miembro_aula_estado CHECK (estado IN ('ACTIVO', 'RETIRADO')),
    CONSTRAINT ck_miembro_aula_retiro CHECK (
        (estado = 'ACTIVO' AND retirado_en IS NULL)
        OR (estado = 'RETIRADO' AND retirado_en IS NOT NULL)
    )
);

-- Unit of the classroom programme, ordered inside the classroom.
CREATE TABLE aul.unidad (
    tenant_id  uuid        NOT NULL,
    id         uuid        NOT NULL,
    aula_id    uuid        NOT NULL,
    titulo     text        NOT NULL,
    descripcion text,
    orden      smallint    NOT NULL,
    inicia_en  date,
    termina_en date,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_unidad PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_unidad_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_unidad_aula_orden UNIQUE (tenant_id, aula_id, orden),
    CONSTRAINT uq_unidad_aula_id UNIQUE (tenant_id, aula_id, id),
    CONSTRAINT ck_unidad_orden CHECK (orden > 0),
    CONSTRAINT ck_unidad_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_unidad_fechas CHECK (
        inicia_en IS NULL OR termina_en IS NULL OR termina_en >= inicia_en
    )
);

-- Announcement published in a classroom.
CREATE TABLE aul.anuncio (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    aula_id        uuid        NOT NULL,
    autor_id       uuid        NOT NULL,
    titulo         text        NOT NULL,
    contenido      text        NOT NULL,
    fijado         boolean     NOT NULL DEFAULT false,
    publicado_en   timestamptz NOT NULL DEFAULT now(),
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_anuncio PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_anuncio_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_anuncio_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_anuncio_contenido CHECK (btrim(contenido) <> '')
);

-- Entry of the classroom calendar.
CREATE TABLE aul.actividad_calendario (
    tenant_id  uuid        NOT NULL,
    id         uuid        NOT NULL,
    aula_id    uuid        NOT NULL,
    titulo     text        NOT NULL,
    descripcion text,
    tipo       text        NOT NULL,
    inicio_en  timestamptz NOT NULL,
    fin_en     timestamptz NOT NULL,
    todo_el_dia boolean    NOT NULL DEFAULT false,
    creada_por uuid        NOT NULL,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_actividad_calendario PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_actividad_calendario_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_actividad_calendario_tipo
        CHECK (tipo IN ('CLASE', 'EVALUACION', 'ENTREGA', 'EVENTO')),
    CONSTRAINT ck_actividad_calendario_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_actividad_calendario_fechas CHECK (fin_en >= inicio_en)
);

-- Graded or tracked activity of the classroom, optionally linked to a unit.
CREATE TABLE aul.actividad_aula (
    tenant_id       uuid        NOT NULL,
    id              uuid        NOT NULL,
    aula_id         uuid        NOT NULL,
    unidad_id       uuid,
    titulo          text        NOT NULL,
    instrucciones   text,
    tipo            text        NOT NULL,
    fecha_entrega   timestamptz,
    puntaje_maximo  numeric(5, 2),
    estado          text        NOT NULL DEFAULT 'BORRADOR',
    creada_en       timestamptz NOT NULL DEFAULT now(),
    actualizada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_actividad_aula PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_actividad_aula_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_actividad_aula_unidad FOREIGN KEY (tenant_id, aula_id, unidad_id)
        REFERENCES aul.unidad (tenant_id, aula_id, id),
    CONSTRAINT ck_actividad_aula_tipo
        CHECK (tipo IN ('TAREA', 'CUESTIONARIO', 'PROYECTO', 'FORO')),
    CONSTRAINT ck_actividad_aula_estado
        CHECK (estado IN ('BORRADOR', 'PUBLICADA', 'CERRADA')),
    CONSTRAINT ck_actividad_aula_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_actividad_aula_puntaje CHECK (
        puntaje_maximo IS NULL OR (puntaje_maximo > 0 AND puntaje_maximo <= 100)
    )
);

-- Video call link of the classroom. The URL is not a secret, but it is personal data of the class.
CREATE TABLE aul.enlace_videollamada (
    tenant_id  uuid        NOT NULL,
    id         uuid        NOT NULL,
    aula_id    uuid        NOT NULL,
    proveedor  text        NOT NULL,
    url        text        NOT NULL,
    creado_por uuid        NOT NULL,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    expira_en  timestamptz,
    activo     boolean     NOT NULL DEFAULT true,
    CONSTRAINT pk_enlace_videollamada PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_enlace_videollamada_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_enlace_videollamada_proveedor
        CHECK (proveedor IN ('ZOOM', 'MEET', 'TEAMS', 'OTRO')),
    CONSTRAINT ck_enlace_videollamada_url CHECK (url ~* '^https?://')
);

-- Transactional outbox of the service. It is written in the same transaction as the change.
CREATE TABLE aul.outbox (
    id            uuid        NOT NULL,
    tenant_id     uuid        NOT NULL,
    agregado_tipo text        NOT NULL,
    agregado_id   uuid        NOT NULL,
    evento_tipo   text        NOT NULL,
    payload       jsonb       NOT NULL,
    ocurrido_en   timestamptz NOT NULL DEFAULT now(),
    publicado_en  timestamptz,
    intentos      smallint    NOT NULL DEFAULT 0,
    ultimo_error  text,
    CONSTRAINT pk_outbox PRIMARY KEY (id),
    CONSTRAINT ck_outbox_agregado_tipo CHECK (btrim(agregado_tipo) <> ''),
    CONSTRAINT ck_outbox_evento_tipo CHECK (btrim(evento_tipo) <> ''),
    CONSTRAINT ck_outbox_intentos CHECK (intentos >= 0)
);

-- Inbox of consumed messages: one row per consumer and message, so a redelivery is ignored.
CREATE TABLE aul.inbox (
    tenant_id    uuid        NOT NULL,
    mensaje_id   uuid        NOT NULL,
    consumidor   text        NOT NULL,
    procesado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_inbox PRIMARY KEY (tenant_id, consumidor, mensaje_id),
    CONSTRAINT ck_inbox_consumidor CHECK (btrim(consumidor) <> '')
);

-- Indexes behind the queries by classroom. Every one starts with tenant_id because the RLS
-- policy always filters by it, so the planner can use the index without a sequential scan.
CREATE INDEX ix_aula_docente ON aul.aula (tenant_id, docente_id);
CREATE INDEX ix_miembro_aula_aula ON aul.miembro_aula (tenant_id, aula_id, rol);
CREATE INDEX ix_unidad_aula ON aul.unidad (tenant_id, aula_id, orden);
CREATE INDEX ix_anuncio_aula ON aul.anuncio (tenant_id, aula_id, publicado_en DESC);
CREATE INDEX ix_actividad_calendario_aula
    ON aul.actividad_calendario (tenant_id, aula_id, inicio_en);
CREATE INDEX ix_actividad_aula_aula
    ON aul.actividad_aula (tenant_id, aula_id, fecha_entrega);
CREATE INDEX ix_actividad_aula_unidad ON aul.actividad_aula (tenant_id, aula_id, unidad_id);
CREATE INDEX ix_enlace_videollamada_aula ON aul.enlace_videollamada (tenant_id, aula_id);
CREATE INDEX ix_outbox_pendientes ON aul.outbox (tenant_id, ocurrido_en)
    WHERE publicado_en IS NULL;
CREATE INDEX ix_inbox_procesado_en ON aul.inbox (procesado_en);

-- Row-level security on every table, including the owner: a migration cannot read another
-- institution's rows by accident either.
ALTER TABLE aul.aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.aula FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.aula
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.miembro_aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.miembro_aula FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.miembro_aula
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.unidad ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.unidad FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.unidad
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.anuncio ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.anuncio FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.anuncio
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.actividad_calendario ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.actividad_calendario FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.actividad_calendario
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.actividad_aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.actividad_aula FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.actividad_aula
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.enlace_videollamada ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.enlace_videollamada FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.enlace_videollamada
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.outbox
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE aul.inbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.inbox FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.inbox
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- The service can use the tables but cannot create or change them.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA aul TO ${runtimeRole};
ALTER DEFAULT PRIVILEGES IN SCHEMA aul
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${runtimeRole};
