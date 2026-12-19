-- The alert of an access made to give support, and the security breaches of an institution.

ALTER TABLE aud.anomaly_alert DROP CONSTRAINT type_values;
ALTER TABLE aud.anomaly_alert ADD CONSTRAINT type_values CHECK (
    type IN ('UNUSUAL_ACCESS_VOLUME', 'SEQUENCE_GAP', 'SILENT_PRODUCER', 'INTEGRITY_FAILURE',
             'SUPPORT_ACCESS')
);

CREATE TABLE aud.breach (
    tenant_id     uuid        NOT NULL,
    id            uuid        NOT NULL,
    registered_at timestamptz NOT NULL,
    registered_by uuid        NOT NULL,
    known_at      timestamptz NOT NULL,
    summary       text        NOT NULL CHECK (length(summary) BETWEEN 1 AND 2000),
    period_from   timestamptz NOT NULL,
    period_to     timestamptz NOT NULL,
    actor_id      uuid,
    resource_type text,
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT period_order CHECK (period_from < period_to)
);

-- What each breach reached, fixed when it was registered.
CREATE TABLE aud.breach_affected (
    tenant_id     uuid NOT NULL,
    breach_id     uuid NOT NULL,
    resource_type text NOT NULL,
    resource_id   uuid NOT NULL,
    PRIMARY KEY (tenant_id, breach_id, resource_type, resource_id),
    FOREIGN KEY (tenant_id, breach_id) REFERENCES aud.breach (tenant_id, id)
);

ALTER TABLE aud.breach ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.breach FORCE ROW LEVEL SECURITY;
ALTER TABLE aud.breach_affected ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.breach_affected FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON aud.breach
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
CREATE POLICY tenant_isolation ON aud.breach_affected
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

-- A breach and what it reached are evidence: append-only, like the rest of the trail.
CREATE TRIGGER refuse_update_delete
    BEFORE UPDATE OR DELETE ON aud.breach
    FOR EACH ROW EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_truncate
    BEFORE TRUNCATE ON aud.breach
    FOR EACH STATEMENT EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_update_delete
    BEFORE UPDATE OR DELETE ON aud.breach_affected
    FOR EACH ROW EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_truncate
    BEFORE TRUNCATE ON aud.breach_affected
    FOR EACH STATEMENT EXECUTE FUNCTION aud.reject_change();

GRANT SELECT, INSERT ON aud.breach TO aud_app;
GRANT SELECT, INSERT ON aud.breach_affected TO aud_app;
