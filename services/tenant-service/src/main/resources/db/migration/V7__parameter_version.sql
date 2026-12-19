-- The versions of the parameters of the institution. A parameter changes by adding a version that
-- starts on a later day; the day it stops is the day before the next version starts, so no row is
-- ever updated. The application can read and add rows, nothing else. author_id is empty when the
-- installation wrote the row or the token does not identify a person.
CREATE TABLE ten.parameter_version (
    tenant_id uuid NOT NULL,
    code text NOT NULL CHECK (code ~ '^[A-Z][A-Z0-9_]{0,59}$'),
    valid_from date NOT NULL,
    value jsonb NOT NULL,
    author_id uuid,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    supporting_document text CHECK (char_length(supporting_document) BETWEEN 1 AND 200),
    PRIMARY KEY (tenant_id, code, valid_from)
);

-- The initial value of an institution that was installed before this table existed. The migration
-- runs without a tenant, and the policy of the institution table is forced for its owner too, so
-- the force is lifted for this statement only (the migration is one transaction).
ALTER TABLE ten.institution NO FORCE ROW LEVEL SECURITY;

INSERT INTO ten.parameter_version (tenant_id, code, valid_from, value)
SELECT tenant_id, 'GRADING_PERIODS', DATE '2000-01-01', '{"count": 3, "type": "TRIMESTRAL"}'::jsonb
FROM ten.institution;

ALTER TABLE ten.institution FORCE ROW LEVEL SECURITY;

ALTER TABLE ten.parameter_version ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.parameter_version FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.parameter_version
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON ten.parameter_version TO ten_app;
