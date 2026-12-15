-- Academic relationship projections used by attendance authorization.
-- The rows come from the authorized module B projection; the service never trusts token claims for
-- object-level relationships. An empty table denies the operation, so the projection must be
-- populated before attendance is enabled for an institution.
CREATE TABLE aula_docente (
    tenant_id  uuid NOT NULL,
    aula_id    uuid NOT NULL,
    docente_id uuid NOT NULL,
    PRIMARY KEY (tenant_id, aula_id, docente_id)
);

CREATE TABLE aula_estudiante (
    tenant_id     uuid NOT NULL,
    aula_id       uuid NOT NULL,
    estudiante_id uuid NOT NULL,
    PRIMARY KEY (tenant_id, aula_id, estudiante_id)
);

CREATE TABLE representante_estudiante (
    tenant_id       uuid NOT NULL,
    representante_id uuid NOT NULL,
    estudiante_id   uuid NOT NULL,
    PRIMARY KEY (tenant_id, representante_id, estudiante_id)
);

CREATE INDEX ix_representante_estudiante_estudiante
    ON representante_estudiante (tenant_id, estudiante_id);

DO $$
DECLARE
    table_name text;
BEGIN
    FOREACH table_name IN ARRAY
        ARRAY['aula_docente', 'aula_estudiante', 'representante_estudiante']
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
