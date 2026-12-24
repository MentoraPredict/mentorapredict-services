-- Absence rules, file-service evidence identifiers and the justification Idempotency-Key.
-- Evidence bytes never enter attendance-service: the row keeps the identifier issued by the
-- Module A file service. Legacy object keys stay readable for previously stored requests.

CREATE TABLE regla_inasistencia (
    tenant_id               uuid     PRIMARY KEY,
    dias_correccion         smallint NOT NULL CHECK (dias_correccion BETWEEN 0 AND 30),
    dias_falta_consecutiva  smallint NOT NULL CHECK (dias_falta_consecutiva BETWEEN 2 AND 10),
    umbral_preaviso         smallint NOT NULL CHECK (umbral_preaviso BETWEEN 0 AND 100),
    umbral_critico          smallint NOT NULL CHECK (umbral_critico BETWEEN 0 AND 100),
    version                 bigint   NOT NULL DEFAULT 1 CHECK (version >= 1),
    actualizada_en          timestamptz NOT NULL,
    actualizada_por         uuid,
    CONSTRAINT ck_regla_umbrales CHECK (umbral_critico <= umbral_preaviso)
);

ALTER TABLE attendance_justification
    ALTER COLUMN evidence_object_key DROP NOT NULL,
    ADD COLUMN evidence_file_id varchar(200),
    ADD COLUMN idempotency_key varchar(200);

ALTER TABLE attendance_justification
    ADD CONSTRAINT ck_justification_evidence CHECK (
        (evidence_object_key IS NOT NULL AND length(btrim(evidence_object_key)) > 0)
        OR (evidence_file_id IS NOT NULL AND length(btrim(evidence_file_id)) > 0)
    );

CREATE UNIQUE INDEX ux_justification_idempotency
    ON attendance_justification (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

DO $$
BEGIN
    EXECUTE 'ALTER TABLE regla_inasistencia ENABLE ROW LEVEL SECURITY';
    EXECUTE 'ALTER TABLE regla_inasistencia FORCE ROW LEVEL SECURITY';
    EXECUTE format(
        'CREATE POLICY aislamiento_tenant ON regla_inasistencia USING (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid) WITH CHECK (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)');
    EXECUTE 'GRANT SELECT, INSERT, UPDATE, DELETE ON regla_inasistencia TO ${runtimeRole}';
END $$;
