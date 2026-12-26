-- CNT schema: content, immutable versions, file references and quarantine (MPC-425, T-S2-01).
--
-- Every table belongs to one institution (tenant). Row-level security, forced for the table owner
-- too, keeps one institution from reading or writing another institution's rows. The service sets
-- app.tenant_id inside each transaction; the policies compare tenant_id with it.
--
-- CNT never stores file bytes, bucket names or physical paths: file-service owns the objects and
-- this schema only keeps opaque file identifiers and their revision state.
--
-- The migration runs as ${migrationRole}, which owns the schema. The running service uses
-- ${runtimeRole}, which can only use the tables and can never bypass row-level security.

CREATE SCHEMA IF NOT EXISTS cnt AUTHORIZATION ${migrationRole};

GRANT USAGE ON SCHEMA cnt TO ${runtimeRole};

-- Working copy and metadata of a content record. tipo/estado and the body shape are enforced by
-- the database too, so a bug in the application cannot persist an inconsistent row.
CREATE TABLE cnt.contenido (
    tenant_id       uuid        NOT NULL,
    id              uuid        NOT NULL,
    aula_id         uuid        NOT NULL,
    unidad_id       uuid        NOT NULL,
    titulo          text        NOT NULL,
    descripcion     text,
    tipo            text        NOT NULL,
    contenido_texto text,
    url             text,
    archivo_id      uuid,
    estado          text        NOT NULL DEFAULT 'BORRADOR',
    version         bigint      NOT NULL DEFAULT 0,
    ultima_version  integer     NOT NULL DEFAULT 0,
    autor_id        uuid        NOT NULL,
    creado_en       timestamptz NOT NULL DEFAULT now(),
    actualizado_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_contenido PRIMARY KEY (tenant_id, id),
    CONSTRAINT ck_contenido_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_contenido_descripcion
        CHECK (descripcion IS NULL OR char_length(descripcion) <= 2000),
    CONSTRAINT ck_contenido_tipo CHECK (tipo IN ('TEXTO', 'ENLACE', 'ARCHIVO')),
    CONSTRAINT ck_contenido_estado
        CHECK (estado IN ('BORRADOR', 'EN_CUARENTENA', 'PUBLICADO')),
    CONSTRAINT ck_contenido_cuerpo CHECK (
        (tipo = 'TEXTO'
            AND contenido_texto IS NOT NULL
            AND btrim(contenido_texto) <> ''
            AND url IS NULL
            AND archivo_id IS NULL)
        OR (tipo = 'ENLACE'
            AND url IS NOT NULL
            AND url ~* '^https?://'
            AND contenido_texto IS NULL
            AND archivo_id IS NULL)
        OR (tipo = 'ARCHIVO'
            AND archivo_id IS NOT NULL
            AND contenido_texto IS NULL
            AND url IS NULL)
    ),
    CONSTRAINT ck_contenido_version CHECK (version >= 0),
    CONSTRAINT ck_contenido_ultima_version CHECK (ultima_version >= 0)
);

COMMENT ON TABLE cnt.contenido IS
    'Working copy of a content record; published snapshots live in cnt.version_contenido.';

-- Append-only history of published snapshots. Each row is an immutable copy: publishing a new
-- version inserts a new row with the next sequential number and never updates the previous one.
CREATE TABLE cnt.version_contenido (
    tenant_id       uuid        NOT NULL,
    id              uuid        NOT NULL,
    contenido_id    uuid        NOT NULL,
    numero          integer     NOT NULL,
    titulo          text        NOT NULL,
    descripcion     text,
    tipo            text        NOT NULL,
    contenido_texto text,
    url             text,
    archivo_id      uuid,
    publicado_por   uuid        NOT NULL,
    publicado_en    timestamptz NOT NULL,
    hash_contenido  text        NOT NULL,
    CONSTRAINT pk_version_contenido PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_version_contenido_contenido FOREIGN KEY (tenant_id, contenido_id)
        REFERENCES cnt.contenido (tenant_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_version_contenido_numero UNIQUE (tenant_id, contenido_id, numero),
    CONSTRAINT ck_version_contenido_numero CHECK (numero >= 1),
    CONSTRAINT ck_version_contenido_titulo CHECK (btrim(titulo) <> ''),
    CONSTRAINT ck_version_contenido_tipo CHECK (tipo IN ('TEXTO', 'ENLACE', 'ARCHIVO')),
    CONSTRAINT ck_version_contenido_hash CHECK (btrim(hash_contenido) <> ''),
    CONSTRAINT ck_version_contenido_cuerpo CHECK (
        (tipo = 'TEXTO'
            AND contenido_texto IS NOT NULL
            AND btrim(contenido_texto) <> ''
            AND url IS NULL
            AND archivo_id IS NULL)
        OR (tipo = 'ENLACE'
            AND url IS NOT NULL
            AND url ~* '^https?://'
            AND contenido_texto IS NULL
            AND archivo_id IS NULL)
        OR (tipo = 'ARCHIVO'
            AND archivo_id IS NOT NULL
            AND contenido_texto IS NULL
            AND url IS NULL)
    )
);

COMMENT ON TABLE cnt.version_contenido IS
    'Immutable snapshots of published content versions, numbered sequentially per content.';

-- Database-level guard: no UPDATE or DELETE is ever accepted on a published version, not even
-- from the owner of the schema.
CREATE FUNCTION cnt.rechazar_cambio_version() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'cnt.version_contenido is append-only; % is not allowed', TG_OP
        USING ERRCODE = 'integrity_constraint_violation';
END;
$$;

CREATE TRIGGER trg_version_contenido_append_only
    BEFORE UPDATE OR DELETE ON cnt.version_contenido
    FOR EACH ROW EXECUTE FUNCTION cnt.rechazar_cambio_version();

-- Local projection of the file metadata owned by file-service. Only the opaque identifier, the
-- revision state and descriptive metadata are stored; never the bytes, the bucket or the path.
CREATE TABLE cnt.referencia_archivo (
    tenant_id      uuid        NOT NULL,
    archivo_id     uuid        NOT NULL,
    estado         text        NOT NULL,
    tipo_mime      text,
    tamano_bytes   bigint,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_referencia_archivo PRIMARY KEY (tenant_id, archivo_id),
    CONSTRAINT ck_referencia_archivo_estado
        CHECK (estado IN ('PENDIENTE', 'DISPONIBLE', 'CUARENTENA', 'RECHAZADO', 'ELIMINADO')),
    CONSTRAINT ck_referencia_archivo_tamano CHECK (tamano_bytes IS NULL OR tamano_bytes >= 0),
    CONSTRAINT ck_referencia_archivo_mime CHECK (tipo_mime IS NULL OR btrim(tipo_mime) <> '')
);

COMMENT ON TABLE cnt.referencia_archivo IS
    'Revision state of a file referenced by content; the binary and its path stay in file-service.';

-- Audit trail of contents moved to EN_CUARENTENA because a referenced file was quarantined,
-- rejected or removed.
CREATE TABLE cnt.cuarentena (
    tenant_id         uuid        NOT NULL,
    id                uuid        NOT NULL,
    contenido_id      uuid        NOT NULL,
    archivo_id        uuid        NOT NULL,
    motivo            text        NOT NULL,
    origen_evento_id  uuid,
    estado            text        NOT NULL DEFAULT 'ACTIVA',
    creada_en         timestamptz NOT NULL DEFAULT now(),
    resuelta_en       timestamptz,
    CONSTRAINT pk_cuarentena PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_cuarentena_contenido FOREIGN KEY (tenant_id, contenido_id)
        REFERENCES cnt.contenido (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_cuarentena_motivo
        CHECK (btrim(motivo) <> '' AND char_length(motivo) <= 500),
    CONSTRAINT ck_cuarentena_estado CHECK (estado IN ('ACTIVA', 'RESUELTA')),
    CONSTRAINT ck_cuarentena_resolucion CHECK (
        (estado = 'ACTIVA' AND resuelta_en IS NULL)
        OR (estado = 'RESUELTA' AND resuelta_en IS NOT NULL)
    )
);

COMMENT ON TABLE cnt.cuarentena IS
    'Quarantine history of contents whose referenced file stopped being available.';

-- Local projection of a published unit of classroom-service (mp.aul.unidad.v1).
CREATE TABLE cnt.unidad_proyeccion (
    tenant_id      uuid        NOT NULL,
    unidad_id      uuid        NOT NULL,
    aula_id        uuid        NOT NULL,
    titulo         text        NOT NULL,
    orden          integer     NOT NULL,
    publicada_en   timestamptz NOT NULL,
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_unidad_proyeccion PRIMARY KEY (tenant_id, unidad_id),
    CONSTRAINT ck_unidad_proyeccion_titulo CHECK (btrim(titulo) <> '')
);

COMMENT ON TABLE cnt.unidad_proyeccion IS
    'Published unit of a classroom, projected from UnidadPublicada; never a second source of truth.';

-- Local projection of a classroom and its titular teacher (mp.aul.aula.v1).
CREATE TABLE cnt.aula_proyeccion (
    tenant_id      uuid        NOT NULL,
    aula_id        uuid        NOT NULL,
    docente_id     uuid        NOT NULL,
    nombre         text        NOT NULL,
    estado         text        NOT NULL,
    actualizada_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_aula_proyeccion PRIMARY KEY (tenant_id, aula_id),
    CONSTRAINT ck_aula_proyeccion_estado CHECK (btrim(estado) <> '')
);

COMMENT ON TABLE cnt.aula_proyeccion IS
    'Classroom and its titular teacher, projected from AulaCreada; never a second source of truth.';

-- Transactional outbox of the service. It is written in the same transaction as the change.
CREATE TABLE cnt.outbox (
    id             uuid        NOT NULL,
    tenant_id      uuid        NOT NULL,
    agregado_tipo  text        NOT NULL,
    agregado_id    uuid        NOT NULL,
    evento_tipo    text        NOT NULL,
    topico         text        NOT NULL,
    correlation_id text        NOT NULL,
    payload        jsonb       NOT NULL,
    ocurrido_en    timestamptz NOT NULL DEFAULT now(),
    publicado_en   timestamptz,
    intentos       smallint    NOT NULL DEFAULT 0,
    ultimo_error   text,
    CONSTRAINT pk_outbox PRIMARY KEY (id),
    CONSTRAINT ck_outbox_agregado_tipo CHECK (btrim(agregado_tipo) <> ''),
    CONSTRAINT ck_outbox_evento_tipo CHECK (btrim(evento_tipo) <> ''),
    CONSTRAINT ck_outbox_topico CHECK (btrim(topico) <> ''),
    CONSTRAINT ck_outbox_correlation CHECK (btrim(correlation_id) <> ''),
    CONSTRAINT ck_outbox_intentos CHECK (intentos >= 0)
);

COMMENT ON TABLE cnt.outbox IS
    'Events committed with the change that produced them, published at least once by the relay.';

-- Tenants that have written at least one outbox row. The relay reads it without RLS to discover
-- the institutions it must visit; it contains identifiers only, no business data.
CREATE TABLE cnt.outbox_tenant (
    tenant_id     uuid        PRIMARY KEY,
    registrado_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE cnt.outbox_tenant IS
    'Tenants with outbox rows; the relay uses it to iterate every institution.';

-- One row per (tenant, key, operation). It is written in the same transaction as the resource,
-- so a failed request leaves no reservation behind and can be retried with the same key.
CREATE TABLE cnt.idempotencia (
    tenant_id  uuid        NOT NULL,
    clave      text        NOT NULL,
    operacion  text        NOT NULL,
    recurso_id uuid        NOT NULL,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_idempotencia PRIMARY KEY (tenant_id, clave, operacion),
    CONSTRAINT ck_idempotencia_clave CHECK (btrim(clave) <> ''),
    CONSTRAINT ck_idempotencia_operacion CHECK (btrim(operacion) <> '')
);

COMMENT ON TABLE cnt.idempotencia IS
    'Reservation of an idempotency key of the CNT API and the resource it produced.';

-- Inbox of consumed events: envelope event identifiers already processed for a tenant, so a
-- redelivery is a no-op.
CREATE TABLE cnt.evento_procesado (
    tenant_id     uuid        NOT NULL,
    evento_id     uuid        NOT NULL,
    procesado_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_evento_procesado PRIMARY KEY (tenant_id, evento_id)
);

COMMENT ON TABLE cnt.evento_procesado IS
    'Envelope ids of events already applied by CNT; redeliveries are ignored.';

-- Indexes behind the queries. Every one starts with tenant_id because the RLS policy always
-- filters by it.
CREATE INDEX ix_contenido_aula ON cnt.contenido (tenant_id, aula_id, estado);
CREATE INDEX ix_contenido_unidad ON cnt.contenido (tenant_id, unidad_id);
CREATE INDEX ix_contenido_archivo ON cnt.contenido (tenant_id, archivo_id)
    WHERE archivo_id IS NOT NULL;
CREATE INDEX ix_contenido_creado ON cnt.contenido (tenant_id, creado_en);
CREATE INDEX ix_version_contenido_listado
    ON cnt.version_contenido (tenant_id, contenido_id, numero);
CREATE INDEX ix_cuarentena_contenido ON cnt.cuarentena (tenant_id, contenido_id);
CREATE UNIQUE INDEX uq_cuarentena_activa
    ON cnt.cuarentena (tenant_id, contenido_id, archivo_id)
    WHERE estado = 'ACTIVA';
CREATE INDEX ix_unidad_proyeccion_aula ON cnt.unidad_proyeccion (tenant_id, aula_id);
CREATE INDEX ix_outbox_pendientes ON cnt.outbox (tenant_id, ocurrido_en)
    WHERE publicado_en IS NULL;
CREATE INDEX ix_idempotencia_creada_en ON cnt.idempotencia (tenant_id, creada_en);
CREATE INDEX ix_evento_procesado_en ON cnt.evento_procesado (procesado_en);

-- Row-level security on every tenant table, including the owner.
ALTER TABLE cnt.contenido ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.contenido FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.contenido
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.version_contenido ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.version_contenido FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.version_contenido
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.referencia_archivo ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.referencia_archivo FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.referencia_archivo
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.cuarentena ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.cuarentena FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.cuarentena
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.unidad_proyeccion ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.unidad_proyeccion FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.unidad_proyeccion
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.aula_proyeccion ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.aula_proyeccion FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.aula_proyeccion
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.outbox
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.idempotencia ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.idempotencia FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.idempotencia
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE cnt.evento_procesado ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.evento_procesado FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.evento_procesado
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- The service can use the tables but cannot create or change them.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA cnt TO ${runtimeRole};
ALTER DEFAULT PRIVILEGES IN SCHEMA cnt
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${runtimeRole};
