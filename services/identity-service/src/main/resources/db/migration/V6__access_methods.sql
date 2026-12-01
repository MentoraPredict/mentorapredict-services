-- How the users of an institution may sign in, and the order the login screen offers it.
-- One row per method once an institution saves its configuration; without rows only the own
-- accounts are offered. No credentials or directory settings are stored here.
CREATE TABLE idn.institution_access_methods (
    tenant_id uuid NOT NULL,
    method text NOT NULL CHECK (method IN ('OWN_ACCOUNTS', 'FEDERATION', 'ACTIVE_DIRECTORY')),
    enabled boolean NOT NULL,
    sort_order smallint NOT NULL CHECK (sort_order BETWEEN 0 AND 2),
    PRIMARY KEY (tenant_id, method)
);

ALTER TABLE idn.institution_access_methods ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.institution_access_methods FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.institution_access_methods
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON idn.institution_access_methods TO idn_app;
