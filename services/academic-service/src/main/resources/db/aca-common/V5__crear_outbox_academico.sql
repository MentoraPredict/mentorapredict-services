CREATE TABLE aca_outbox (
    tenant_id uuid NOT NULL,
    event_id uuid NOT NULL,
    aggregate_type varchar(16) NOT NULL CHECK (aggregate_type IN ('PERIODO', 'GRUPO')),
    aggregate_id uuid NOT NULL,
    aggregate_version bigint NOT NULL CHECK (aggregate_version >= 0),
    event_type varchar(32) NOT NULL CHECK (event_type IN
        ('PeriodoActivado', 'PeriodoCerrado', 'ParaleloCreado', 'CapacidadActualizada')),
    schema_version integer NOT NULL CHECK (schema_version > 0),
    occurred_at timestamptz NOT NULL,
    correlation_id text,
    payload jsonb NOT NULL CHECK (jsonb_typeof(payload) = 'object'),
    published_at timestamptz,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    PRIMARY KEY (tenant_id, event_id),
    CONSTRAINT uq_aca_outbox_version UNIQUE (tenant_id, aggregate_type, aggregate_id, aggregate_version)
);
CREATE INDEX ix_aca_outbox_pendiente ON aca_outbox (tenant_id, occurred_at, event_id)
    WHERE published_at IS NULL;
ALTER TABLE aca_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE aca_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_tenant ON aca_outbox
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT ON aca_outbox TO aca_app;
