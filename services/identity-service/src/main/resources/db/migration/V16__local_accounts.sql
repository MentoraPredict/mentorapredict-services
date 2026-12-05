-- The accounts identity-service keeps itself. A user may have one next to, or instead of, an account
-- in Keycloak, so a user no longer needs a Keycloak identifier.
ALTER TABLE idn.institution_users ALTER COLUMN keycloak_user_id DROP NOT NULL;

-- Only the slow hash of a password is stored. A temporary password is one the system gave and the
-- person has not replaced yet.
CREATE TABLE idn.local_accounts (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    username text NOT NULL
        CHECK (username ~ '^[a-z]+([1-9][0-9]*)?$' AND char_length(username) <= 72),
    password_hash text NOT NULL CHECK (starts_with(password_hash, '$argon2id$')),
    password_temporary boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, user_id),
    UNIQUE (tenant_id, username),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

ALTER TABLE idn.local_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.local_accounts FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.local_accounts
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

-- Accounts cannot be deleted, so a user name that was given is not given again, and neither the
-- user name nor the user of an account changes.
GRANT SELECT, INSERT ON idn.local_accounts TO idn_app;
GRANT UPDATE (password_hash, password_temporary) ON idn.local_accounts TO idn_app;
