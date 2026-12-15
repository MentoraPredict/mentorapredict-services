-- AUL content API support (MPC-422, T-S1-04).
--
-- The service now publishes four aggregates, each on its own topic, so the outbox row must name
-- the topic the relay sends it to. The hourly activity aggregate and the tenant routing table of
-- the activity batch complete the schema.
--
-- The activity table stores counters of a whole classroom in one hour. It has no student
-- identifier, device or IP address: it can never be used to follow a minor.

ALTER TABLE aul.outbox
    ADD COLUMN topico text NOT NULL DEFAULT 'mp.aul.aula.v1';

ALTER TABLE aul.outbox
    ADD CONSTRAINT ck_outbox_topico
    CHECK (btrim(topico) <> '');

COMMENT ON COLUMN aul.outbox.topico IS
    'Topic the relay publishes the event to, one per aggregate.';

CREATE INDEX ix_outbox_topico
    ON aul.outbox (tenant_id, topico)
    WHERE publicado_en IS NULL;

-- Aggregated activity of one classroom in one hour. The hour is the start of the UTC bucket.
CREATE TABLE aul.actividad_hora (
    tenant_id          uuid        NOT NULL,
    aula_id            uuid        NOT NULL,
    hora               timestamptz NOT NULL,
    accesos            integer     NOT NULL DEFAULT 0,
    entregas_a_tiempo  integer     NOT NULL DEFAULT 0,
    entregas_tardias   integer     NOT NULL DEFAULT 0,
    participaciones    integer     NOT NULL DEFAULT 0,
    minutos_actividad  integer     NOT NULL DEFAULT 0,
    actualizada_en     timestamptz NOT NULL DEFAULT now(),
    publicado_en       timestamptz,
    CONSTRAINT pk_actividad_hora PRIMARY KEY (tenant_id, aula_id, hora),
    CONSTRAINT fk_actividad_hora_aula FOREIGN KEY (tenant_id, aula_id)
        REFERENCES aul.aula (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_actividad_hora_inicio CHECK (hora = date_trunc('hour', hora)),
    CONSTRAINT ck_actividad_hora_accesos CHECK (accesos >= 0),
    CONSTRAINT ck_actividad_hora_entregas_a_tiempo CHECK (entregas_a_tiempo >= 0),
    CONSTRAINT ck_actividad_hora_entregas_tardias CHECK (entregas_tardias >= 0),
    CONSTRAINT ck_actividad_hora_participaciones CHECK (participaciones >= 0),
    CONSTRAINT ck_actividad_hora_minutos CHECK (minutos_actividad >= 0)
);

COMMENT ON TABLE aul.actividad_hora IS
    'Hourly counters of a classroom; it carries no student identifier.';

CREATE INDEX ix_actividad_hora_aula
    ON aul.actividad_hora (tenant_id, aula_id, hora DESC);

CREATE INDEX ix_actividad_hora_pendientes
    ON aul.actividad_hora (tenant_id, hora)
    WHERE publicado_en IS NULL;

-- Tenants with at least one activity bucket. The batch reads it without RLS to know which
-- app.tenant_id values it must visit; it contains identifiers only.
CREATE TABLE aul.actividad_tenant (
    tenant_id     uuid        PRIMARY KEY,
    registrado_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE aul.actividad_tenant IS
    'Tenants with activity buckets; the hourly batch uses it to iterate every institution.';

ALTER TABLE aul.actividad_hora ENABLE ROW LEVEL SECURITY;
ALTER TABLE aul.actividad_hora FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON aul.actividad_hora
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE, DELETE ON aul.actividad_hora, aul.actividad_tenant TO ${runtimeRole};
