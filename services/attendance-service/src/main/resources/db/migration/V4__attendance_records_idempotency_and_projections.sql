-- Record versioning, offline metadata, Idempotency-Key ledger and projection staleness guards.
-- A correction increments version, so a stale client can never overwrite a newer state. The
-- device instant is metadata only: the server instant stays authoritative.
ALTER TABLE registro_asistencia
    ADD COLUMN version bigint NOT NULL DEFAULT 0,
    ADD COLUMN dispositivo_registrado_en timestamptz,
    ADD COLUMN dispositivo_offset_minutos integer;

-- One row per tenant, key and operation. A replayed online record or offline batch is detected
-- here and the original record is returned instead of writing a duplicate or a second event.
CREATE TABLE attendance_idempotency (
    tenant_id   uuid         NOT NULL,
    clave       varchar(200) NOT NULL CHECK (length(btrim(clave)) > 0),
    operacion   varchar(40)  NOT NULL CHECK (operacion IN ('record', 'sync')),
    sesion_id   uuid         NOT NULL,
    registro_id uuid,
    creada_en   timestamptz  NOT NULL DEFAULT now(),
    PRIMARY KEY (tenant_id, clave, operacion)
);

-- The outbox is tenant-isolated by row-level security, so the relay cannot discover the tenants
-- that have pending events. This small directory is intentionally outside RLS and is populated by
-- the outbox adapter; it contains no business data.
CREATE TABLE outbox_tenant (tenant_id uuid PRIMARY KEY);

-- Academic relationship projections gain a liveness flag and a business timestamp. An event that
-- arrives out of order only wins when its timestamp is newer than the stored one.
ALTER TABLE aula_docente
    ADD COLUMN vigente boolean NOT NULL DEFAULT true,
    ADD COLUMN actualizado_en timestamptz NOT NULL DEFAULT now();

ALTER TABLE aula_estudiante
    ADD COLUMN vigente boolean NOT NULL DEFAULT true,
    ADD COLUMN actualizado_en timestamptz NOT NULL DEFAULT now();

ALTER TABLE representante_estudiante
    ADD COLUMN vinculo_id uuid,
    ADD COLUMN vigente boolean NOT NULL DEFAULT true,
    ADD COLUMN actualizado_en timestamptz NOT NULL DEFAULT now();

CREATE UNIQUE INDEX ux_representante_vinculo
    ON representante_estudiante (tenant_id, vinculo_id)
    WHERE vinculo_id IS NOT NULL;

CREATE INDEX ix_aula_docente_vigente
    ON aula_docente (tenant_id, aula_id, docente_id)
    WHERE vigente;

CREATE INDEX ix_aula_estudiante_vigente
    ON aula_estudiante (tenant_id, aula_id, estudiante_id)
    WHERE vigente;

DO $$
BEGIN
    EXECUTE 'ALTER TABLE attendance_idempotency ENABLE ROW LEVEL SECURITY';
    EXECUTE 'ALTER TABLE attendance_idempotency FORCE ROW LEVEL SECURITY';
    EXECUTE format(
        'CREATE POLICY aislamiento_tenant ON attendance_idempotency USING (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid) WITH CHECK (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)');
    EXECUTE 'GRANT SELECT, INSERT, UPDATE, DELETE ON attendance_idempotency TO ${runtimeRole}';
    EXECUTE 'GRANT SELECT, INSERT ON outbox_tenant TO ${runtimeRole}';
END $$;
