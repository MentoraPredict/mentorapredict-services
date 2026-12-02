-- The access providers of each institution, in the order the login screen offers them. They replace
-- the three fixed methods: an institution may keep several providers of one kind. No secrets or
-- credentials are stored here.
CREATE TABLE idn.access_providers (
    tenant_id uuid NOT NULL,
    provider_id uuid NOT NULL,
    kind text NOT NULL CHECK (kind IN ('KEYCLOAK', 'OIDC', 'SAML', 'ACTIVE_DIRECTORY')),
    name text NOT NULL CHECK (name = btrim(name) AND char_length(name) BETWEEN 1 AND 80),
    enabled boolean NOT NULL,
    sort_order smallint NOT NULL CHECK (sort_order BETWEEN 0 AND 19),
    PRIMARY KEY (tenant_id, provider_id)
);

CREATE UNIQUE INDEX access_providers_name ON idn.access_providers (tenant_id, lower(name));

-- The Keycloak accounts of an institution are a provider whose identifier depends only on the
-- institution, so accounts can refer to it whether or not the institution saved its providers.
-- Same value as AccessProviders.ownAccountsId (a name-based UUID, version 3).
CREATE FUNCTION idn.own_accounts_provider_id(institution uuid) RETURNS uuid
    LANGUAGE sql IMMUTABLE
    AS $$
        SELECT encode(
                   set_byte(
                       set_byte(digest, 6, (get_byte(digest, 6) & 15) | 48),
                       8, (get_byte(digest, 8) & 63) | 128),
                   'hex')::uuid
        FROM (SELECT decode(md5('mentora:keycloak:' || institution::text), 'hex') AS digest) AS name
    $$;

-- What institutions had saved is kept. Row-level security is forced on the old table and the role
-- running this migration works for no institution, so it would copy nothing without an error. The
-- force is lifted only while copying; the migration runs in one transaction.
ALTER TABLE idn.institution_access_methods NO FORCE ROW LEVEL SECURITY;

INSERT INTO idn.access_providers (tenant_id, provider_id, kind, name, enabled, sort_order)
SELECT tenant_id,
       CASE method
           WHEN 'OWN_ACCOUNTS' THEN idn.own_accounts_provider_id(tenant_id)
           ELSE gen_random_uuid()
       END,
       CASE method
           WHEN 'OWN_ACCOUNTS' THEN 'KEYCLOAK'
           WHEN 'FEDERATION' THEN 'OIDC'
           ELSE 'ACTIVE_DIRECTORY'
       END,
       CASE method
           WHEN 'OWN_ACCOUNTS' THEN 'Cuentas propias'
           WHEN 'FEDERATION' THEN 'Federación'
           ELSE 'Active Directory'
       END,
       enabled,
       sort_order
FROM idn.institution_access_methods;

-- The old table is no longer used. It stays so the previous version can be restored; a later
-- migration removes it.
ALTER TABLE idn.institution_access_methods FORCE ROW LEVEL SECURITY;

ALTER TABLE idn.access_providers ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.access_providers FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.access_providers
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON idn.access_providers TO idn_app;
