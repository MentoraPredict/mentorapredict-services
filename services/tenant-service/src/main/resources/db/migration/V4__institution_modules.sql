-- The modules of the platform for each institution. A module that is not contracted cannot be on.
CREATE TABLE ten.institution_module (
    tenant_id uuid NOT NULL,
    code text NOT NULL CHECK (code ~ '^MOD-[0-9]{2}$'),
    contracted boolean NOT NULL,
    enabled boolean NOT NULL,
    PRIMARY KEY (tenant_id, code),
    CHECK (contracted OR NOT enabled)
);

ALTER TABLE ten.institution_module ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.institution_module FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.institution_module
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON ten.institution_module TO ten_app;
