-- AUL API support (MPC-421, T-S1-03).
--
-- Three additions are needed by the classroom REST API and its outbox relay:
--
--   1. The correlation identifier of each produced event, so a consumer can follow one request
--      across services.
--   2. The idempotency ledger of POST /v1/aulas. A client retry with the same Idempotency-Key
--      must return the same classroom and create no second row.
--   3. A small tenant-routing table for the scheduled relay. The relay must discover the tenants
--      with pending events before it can set app.tenant_id, and the forced RLS of aul.outbox
--      hides every row when no tenant is set. The routing table stores identifiers only, so it
--      does not need row-level security.

ALTER TABLE aul.outbox
    ADD COLUMN correlation_id text;

ALTER TABLE aul.outbox
    ADD CONSTRAINT ck_outbox_correlation
    CHECK (correlation_id IS NULL OR btrim(correlation_id) <> '');

COMMENT ON COLUMN aul.outbox.correlation_id IS
    'Correlation identifier of the request that produced the event.';

-- One row per (tenant, key, operation). It is written in the same transaction as the resource,
-- so a failed request leaves no reservation behind and can be retried with the same key.
CREATE TABLE aul.idempotencia (
    tenant_id  uuid        NOT NULL,
    clave      text        NOT NULL,
    operacion  text        NOT NULL,
    recurso_id uuid        NOT NULL,
    creada_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_idempotencia PRIMARY KEY (tenant_id, clave, operacion),
    CONSTRAINT ck_idempotencia_clave CHECK (btrim(clave) <> ''),
    CONSTRAINT ck_idempotencia_operacion CHECK (btrim(operacion) <> '')
);

COMMENT ON TABLE aul.idempotencia IS
    'Reservation of an idempotency key and the resource it produced.';

CREATE INDEX ix_idempotencia_creada_en ON aul.idempotencia (tenant_id, creada_en);

-- Tenants that have written at least one outbox row. The relay reads it without RLS to know which
-- app.tenant_id values it must visit; it contains no business data.
CREATE TABLE aul.outbox_tenant (
    tenant_id     uuid        PRIMARY KEY,
    registrado_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE aul.outbox_tenant IS
    'Tenants with outbox rows; the relay uses it to iterate every institution.';

ALTER TABLE aul.idempotencia ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.idempotencia FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.idempotencia
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE, DELETE ON aul.idempotencia, aul.outbox_tenant TO ${runtimeRole};
