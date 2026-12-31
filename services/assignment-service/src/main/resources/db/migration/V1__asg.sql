-- ASG schema: assignments, optional rubric, controlled publication and outbox (MPC-428, T-S2-04).
--
-- Every table belongs to one institution (tenant). Row-level security, forced for the table owner
-- too, keeps one institution from reading or writing another institution's rows. The service sets
-- app.tenant_id inside each transaction; the policies compare tenant_id with it.
--
-- Due dates are stored as UTC timestamptz. The institution time zone (America/Guayaquil by
-- default) is a presentation and evaluation rule applied by the service with java.time.ZoneId.
--
-- The migration runs as ${migrationRole}, which owns the schema. The running service uses
-- ${runtimeRole}, which can only use the tables and can never bypass row-level security.

CREATE SCHEMA IF NOT EXISTS asg AUTHORIZATION ${migrationRole};

GRANT USAGE ON SCHEMA asg TO ${runtimeRole};

-- Assignment aggregate. A BORRADOR assignment is hidden from students; PUBLICADA is only reached
-- through the publication use case of the titular classroom teacher.
CREATE TABLE asg.tarea (
    tenant_id               uuid        NOT NULL,
    id                      uuid        NOT NULL,
    aula_id                 uuid        NOT NULL,
    unidad_id               uuid,
    titulo                  text        NOT NULL,
    descripcion             text,
    puntaje_maximo          numeric(5, 2) NOT NULL,
    vence_en                timestamptz NOT NULL,
    permite_entrega_tardia  boolean     NOT NULL DEFAULT false,
    estado                  text        NOT NULL DEFAULT 'BORRADOR',
    publicada_en            timestamptz,
    publicada_por           uuid,
    creada_por              uuid        NOT NULL,
    version                 bigint      NOT NULL DEFAULT 0,
    creada_en               timestamptz NOT NULL DEFAULT now(),
    actualizada_en          timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_tarea PRIMARY KEY (tenant_id, id),
    CONSTRAINT ck_tarea_titulo
        CHECK (btrim(titulo) <> '' AND char_length(titulo) <= 200),
    CONSTRAINT ck_tarea_descripcion
        CHECK (descripcion IS NULL OR char_length(descripcion) <= 20000),
    CONSTRAINT ck_tarea_puntaje
        CHECK (puntaje_maximo > 0 AND puntaje_maximo <= 100),
    CONSTRAINT ck_tarea_estado
        CHECK (estado IN ('BORRADOR', 'PUBLICADA')),
    CONSTRAINT ck_tarea_publicacion CHECK (
        (estado = 'BORRADOR' AND publicada_en IS NULL AND publicada_por IS NULL)
        OR (estado = 'PUBLICADA' AND publicada_en IS NOT NULL AND publicada_por IS NOT NULL)
    ),
    CONSTRAINT ck_tarea_version CHECK (version >= 0)
);

COMMENT ON TABLE asg.tarea IS
    'Assignment of a classroom; drafts never reach students and due dates are stored in UTC.';

-- Optional rubric of an assignment. There is at most one rubric per assignment; its criteria live
-- in asg.criterio_rubrica and are validated to add up to 100 percent.
CREATE TABLE asg.rubrica (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    tarea_id       uuid        NOT NULL,
    creada_en      timestamptz NOT NULL DEFAULT now(),
    actualizada_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_rubrica PRIMARY KEY (tenant_id, id),
    CONSTRAINT uq_rubrica_tarea UNIQUE (tenant_id, tarea_id),
    CONSTRAINT fk_rubrica_tarea FOREIGN KEY (tenant_id, tarea_id)
        REFERENCES asg.tarea (tenant_id, id) ON DELETE CASCADE
);

COMMENT ON TABLE asg.rubrica IS
    'Optional rubric of an assignment; criteria weights are stored in asg.criterio_rubrica.';

-- Criteria of a rubric. Weight is a percentage with two decimals; the application and the
-- database routine below reject rubrics whose weights do not add up to exactly 100.
CREATE TABLE asg.criterio_rubrica (
    tenant_id    uuid          NOT NULL,
    id           uuid          NOT NULL,
    rubrica_id   uuid          NOT NULL,
    orden        smallint      NOT NULL,
    descripcion  text          NOT NULL,
    porcentaje   numeric(5, 2) NOT NULL,
    CONSTRAINT pk_criterio_rubrica PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_criterio_rubrica_rubrica FOREIGN KEY (tenant_id, rubrica_id)
        REFERENCES asg.rubrica (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_criterio_rubrica_orden UNIQUE (tenant_id, rubrica_id, orden),
    CONSTRAINT ck_criterio_rubrica_orden CHECK (orden >= 1),
    CONSTRAINT ck_criterio_rubrica_descripcion
        CHECK (btrim(descripcion) <> '' AND char_length(descripcion) <= 500),
    CONSTRAINT ck_criterio_rubrica_porcentaje
        CHECK (porcentaje > 0 AND porcentaje <= 100)
);

COMMENT ON TABLE asg.criterio_rubrica IS
    'Weighted criteria of a rubric; weights of one rubric always add up to 100 percent.';

-- Deferred database guard for the 100 percent rule. It runs at commit so criteria of a rubric can
-- be inserted one row at a time and still be checked as a whole before the transaction completes.
CREATE FUNCTION asg.validar_suma_rubrica() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_tenant uuid;
    v_rubrica uuid;
    suma numeric(7, 2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_tenant := OLD.tenant_id;
        v_rubrica := OLD.rubrica_id;
    ELSE
        v_tenant := NEW.tenant_id;
        v_rubrica := NEW.rubrica_id;
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM asg.rubrica
         WHERE tenant_id = v_tenant
           AND id = v_rubrica
    ) THEN
        RETURN NULL;
    END IF;
    SELECT COALESCE(SUM(porcentaje), 0) INTO suma
      FROM asg.criterio_rubrica
     WHERE tenant_id = v_tenant
       AND rubrica_id = v_rubrica;
    IF suma <> 100 THEN
        RAISE EXCEPTION 'ASG-RUBRICA-SUMA: the rubric criteria must add up to 100 percent (current sum: %)', suma
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_criterio_rubrica_suma
    AFTER INSERT OR UPDATE OR DELETE ON asg.criterio_rubrica
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION asg.validar_suma_rubrica();

-- Local projection of a classroom and its titular teacher (mp.aul.aula.v1).
CREATE TABLE asg.aula_proyeccion (
    tenant_id      uuid        NOT NULL,
    aula_id        uuid        NOT NULL,
    docente_id     uuid        NOT NULL,
    nombre         text        NOT NULL,
    estado         text        NOT NULL,
    actualizada_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_aula_proyeccion PRIMARY KEY (tenant_id, aula_id),
    CONSTRAINT ck_aula_proyeccion_estado CHECK (btrim(estado) <> '')
);

COMMENT ON TABLE asg.aula_proyeccion IS
    'Classroom and its titular teacher, projected from AulaCreada; never a second source of truth.';

-- Local projection of a published unit of classroom-service (mp.aul.unidad.v1).
CREATE TABLE asg.unidad_proyeccion (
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

COMMENT ON TABLE asg.unidad_proyeccion IS
    'Published unit of a classroom, projected from UnidadPublicada; never a second source of truth.';

-- Transactional outbox of the service. It is written in the same transaction as the change.
-- clave_particion carries the topic partition key (aulaId for mp.asg.tarea.v1), never tenantId.
CREATE TABLE asg.outbox (
    id             uuid        NOT NULL,
    tenant_id      uuid        NOT NULL,
    agregado_tipo  text        NOT NULL,
    agregado_id    uuid        NOT NULL,
    clave_particion uuid       NOT NULL,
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

COMMENT ON TABLE asg.outbox IS
    'Events committed with the change that produced them, published at least once by the relay.';

-- Tenants that have written at least one outbox row. The relay reads it without RLS to discover
-- the institutions it must visit; it contains identifiers only, no business data.
CREATE TABLE asg.outbox_tenant (
    tenant_id     uuid        PRIMARY KEY,
    registrado_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE asg.outbox_tenant IS
    'Tenants with outbox rows; the relay uses it to iterate every institution.';

-- One row per (tenant, key, operation). It is written in the same transaction as the resource,
-- so a failed request leaves no reservation behind and can be retried with the same key.
CREATE TABLE asg.idempotencia (
    tenant_id  uuid        NOT NULL,
    clave      text        NOT NULL,
    operacion  text        NOT NULL,
    recurso_id uuid        NOT NULL,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_idempotencia PRIMARY KEY (tenant_id, clave, operacion),
    CONSTRAINT ck_idempotencia_clave CHECK (btrim(clave) <> ''),
    CONSTRAINT ck_idempotencia_operacion CHECK (btrim(operacion) <> '')
);

COMMENT ON TABLE asg.idempotencia IS
    'Reservation of an idempotency key of the ASG API and the resource it produced.';

-- Inbox of consumed events: envelope event identifiers already processed for a tenant, so a
-- redelivery is a no-op.
CREATE TABLE asg.evento_procesado (
    tenant_id    uuid        NOT NULL,
    evento_id    uuid        NOT NULL,
    procesado_en timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_evento_procesado PRIMARY KEY (tenant_id, evento_id)
);

COMMENT ON TABLE asg.evento_procesado IS
    'Envelope ids of events already applied by ASG; redeliveries are ignored.';

-- Indexes behind the queries. Every one starts with tenant_id because the RLS policy always
-- filters by it.
CREATE INDEX ix_tarea_aula ON asg.tarea (tenant_id, aula_id, estado);
CREATE INDEX ix_tarea_unidad ON asg.tarea (tenant_id, unidad_id)
    WHERE unidad_id IS NOT NULL;
CREATE INDEX ix_tarea_creada ON asg.tarea (tenant_id, creada_en);
CREATE INDEX ix_rubrica_tarea ON asg.rubrica (tenant_id, tarea_id);
CREATE INDEX ix_criterio_rubrica_listado
    ON asg.criterio_rubrica (tenant_id, rubrica_id, orden);
CREATE INDEX ix_unidad_proyeccion_aula ON asg.unidad_proyeccion (tenant_id, aula_id);
CREATE INDEX ix_outbox_pendientes ON asg.outbox (tenant_id, ocurrido_en)
    WHERE publicado_en IS NULL;
CREATE INDEX ix_idempotencia_creada_en ON asg.idempotencia (tenant_id, creada_en);
CREATE INDEX ix_evento_procesado_en ON asg.evento_procesado (procesado_en);

-- Row-level security on every tenant table, including the owner.
ALTER TABLE asg.tarea ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.tarea FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.tarea
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.rubrica ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.rubrica FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.rubrica
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.criterio_rubrica ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.criterio_rubrica FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.criterio_rubrica
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.aula_proyeccion ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.aula_proyeccion FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.aula_proyeccion
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.unidad_proyeccion ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.unidad_proyeccion FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.unidad_proyeccion
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.outbox
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.idempotencia ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.idempotencia FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.idempotencia
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE asg.evento_procesado ENABLE ROW LEVEL SECURITY;
ALTER TABLE asg.evento_procesado FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON asg.evento_procesado
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- The service can use the tables but cannot create or change them.
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA asg TO ${runtimeRole};
ALTER DEFAULT PRIVILEGES IN SCHEMA asg
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO ${runtimeRole};
