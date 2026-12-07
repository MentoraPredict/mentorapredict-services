-- The roles each user holds in an institution: a base role code or CUSTOM:<uuid>. The service
-- checks that the role exists; the database refuses platform roles in any case.
CREATE TABLE idn.user_roles (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role text NOT NULL CHECK (char_length(role) BETWEEN 1 AND 43 AND role !~ '^PLT_'),
    PRIMARY KEY (tenant_id, user_id, role),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

ALTER TABLE idn.user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.user_roles FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.user_roles
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, DELETE ON idn.user_roles TO idn_app;
