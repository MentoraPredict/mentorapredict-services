-- Account-person links are institution-scoped. No credentials are stored here.
CREATE TABLE idn.institution_users (
    tenant_id uuid NOT NULL,
    person_id uuid NOT NULL,
    keycloak_user_id uuid NOT NULL,
    PRIMARY KEY (tenant_id, person_id),
    UNIQUE (tenant_id, keycloak_user_id)
);

ALTER TABLE idn.institution_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.institution_users FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.institution_users
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.institution_users TO idn_app;
