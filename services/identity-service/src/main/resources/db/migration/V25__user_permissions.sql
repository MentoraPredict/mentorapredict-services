-- Permissions given or denied to one user, apart from their roles. A denial wins. A grant names its
-- scopes; an empty value, only allowed in a denial, covers every scope the matrix has.
CREATE TABLE idn.user_permissions (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    permission text NOT NULL CHECK (char_length(permission) BETWEEN 1 AND 80),
    effect text NOT NULL CHECK (effect IN ('GRANT', 'DENY')),
    scopes text NOT NULL CHECK (scopes ~ '^[icthpbg]{0,7}$'),
    CONSTRAINT grant_names_its_scopes CHECK (effect = 'DENY' OR scopes <> ''),
    PRIMARY KEY (tenant_id, user_id, permission, effect),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

ALTER TABLE idn.user_permissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.user_permissions FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.user_permissions
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, DELETE ON idn.user_permissions TO idn_app;
GRANT UPDATE (scopes) ON idn.user_permissions TO idn_app;

-- A change announces either the role or the direct permission that changed.
ALTER TABLE idn.permission_change_outbox ALTER COLUMN role DROP NOT NULL;
ALTER TABLE idn.permission_change_outbox ADD COLUMN permission text;
ALTER TABLE idn.permission_change_outbox
    ADD CONSTRAINT permission_change_names_one CHECK (num_nonnulls(role, permission) = 1);
