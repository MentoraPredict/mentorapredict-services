-- Roles defined by an institution. Their identifier is stable, so renaming one does not change
-- the CUSTOM:<uuid> value that tokens carry. Permissions are checked against the catalogue by the
-- service; the database only keeps what was accepted.
CREATE TABLE idn.custom_roles (
    tenant_id uuid NOT NULL,
    role_id uuid NOT NULL,
    name text NOT NULL CHECK (name = btrim(name) AND char_length(name) BETWEEN 1 AND 80),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, role_id)
);

CREATE UNIQUE INDEX custom_roles_name_unique ON idn.custom_roles (tenant_id, lower(name));

CREATE TABLE idn.custom_role_permissions (
    tenant_id uuid NOT NULL,
    role_id uuid NOT NULL,
    permission text NOT NULL CHECK (permission ~ '^[a-z]+(\.[a-z-]+){2}$'),
    PRIMARY KEY (tenant_id, role_id, permission),
    FOREIGN KEY (tenant_id, role_id) REFERENCES idn.custom_roles (tenant_id, role_id)
);

ALTER TABLE idn.custom_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.custom_roles FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.custom_roles
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.custom_role_permissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.custom_role_permissions FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.custom_role_permissions
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.custom_roles, idn.custom_role_permissions TO idn_app;
