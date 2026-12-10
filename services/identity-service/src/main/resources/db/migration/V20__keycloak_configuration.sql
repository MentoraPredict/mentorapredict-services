CREATE TABLE idn.keycloak_configuration (
    tenant_id uuid PRIMARY KEY,
    base_url text NOT NULL,
    public_url text NOT NULL,
    realm text NOT NULL,
    client_id text NOT NULL,
    protected_secret text NOT NULL
);

ALTER TABLE idn.keycloak_configuration ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.keycloak_configuration FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.keycloak_configuration
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON idn.keycloak_configuration TO idn_app;
