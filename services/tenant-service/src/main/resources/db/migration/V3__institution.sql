-- The institution of the installation. It starts with only a name: the administrator completes the
-- rest. The AMIE can be corrected once written, but the application never erases it.
CREATE TABLE ten.institution (
    tenant_id uuid PRIMARY KEY,
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 200),
    amie text CHECK (char_length(amie) BETWEEN 1 AND 20),
    funding text CHECK (funding IN ('FISCAL', 'FISCOMISIONAL', 'MUNICIPAL', 'PARTICULAR')),
    regime text CHECK (regime IN ('SIERRA_AMAZONIA', 'COSTA_GALAPAGOS')),
    district text CHECK (char_length(district) BETWEEN 1 AND 40),
    area text CHECK (area IN ('URBANA', 'RURAL')),
    status text NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

ALTER TABLE ten.institution ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.institution FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.institution
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON ten.institution TO ten_app;
