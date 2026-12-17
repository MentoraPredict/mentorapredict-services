-- Attendance sessions, explicit student records and transactional event inbox/outbox.
-- Every business table is isolated by institution (tenant) using forced row-level security.

CREATE TABLE sesion_asistencia (
    tenant_id  uuid        NOT NULL,
    id         uuid        NOT NULL,
    aula_id    uuid        NOT NULL,
    fecha      date        NOT NULL,
    estado     varchar(12) NOT NULL CHECK (estado IN ('ABIERTA', 'CERRADA')),
    abierta_en timestamptz NOT NULL,
    cerrada_en timestamptz,
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT uq_sesion_aula_fecha UNIQUE (tenant_id, aula_id, fecha),
    CONSTRAINT ck_sesion_cierre CHECK (
        (estado = 'ABIERTA' AND cerrada_en IS NULL)
        OR (estado = 'CERRADA' AND cerrada_en IS NOT NULL)
    )
);

CREATE TABLE registro_asistencia (
    tenant_id     uuid        NOT NULL,
    id            uuid        NOT NULL,
    sesion_id     uuid        NOT NULL,
    estudiante_id uuid        NOT NULL,
    estado        varchar(24) NOT NULL CHECK (
        estado IN ('PRESENTE', 'ATRASO', 'FALTA_JUSTIFICADA', 'FALTA_INJUSTIFICADA', 'PERMISO')
    ),
    registrada_en timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_registro_sesion
        FOREIGN KEY (tenant_id, sesion_id)
        REFERENCES sesion_asistencia (tenant_id, id),
    CONSTRAINT uq_registro_estudiante_sesion
        UNIQUE (tenant_id, sesion_id, estudiante_id)
);

CREATE INDEX ix_registro_sesion ON registro_asistencia (tenant_id, sesion_id);

CREATE TABLE outbox (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    aggregate_type varchar(80) NOT NULL,
    aggregate_id   uuid        NOT NULL,
    event_type     varchar(120) NOT NULL,
    payload        jsonb       NOT NULL,
    occurred_at    timestamptz NOT NULL,
    published_at   timestamptz,
    attempts       integer     NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    PRIMARY KEY (tenant_id, id)
);

CREATE INDEX ix_outbox_pending
    ON outbox (occurred_at, tenant_id)
    WHERE published_at IS NULL;

CREATE TABLE inbox (
    tenant_id   uuid        NOT NULL,
    event_id    uuid        NOT NULL,
    consumer    varchar(120) NOT NULL,
    received_at timestamptz NOT NULL,
    processed_at timestamptz,
    PRIMARY KEY (tenant_id, event_id, consumer)
);

DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY ARRAY['sesion_asistencia', 'registro_asistencia', 'outbox', 'inbox']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', table_name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', table_name);
        EXECUTE format(
            'CREATE POLICY aislamiento_tenant ON %I USING (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid) WITH CHECK (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)',
            table_name
        );
        EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON %I TO ${runtimeRole}', table_name);
    END LOOP;
END $$;
