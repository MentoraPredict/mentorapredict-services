-- Emergency administrators of each institution: the only credentials identity-service keeps
-- itself. The password is stored as a slow hash and the second factor encrypted with a key that
-- lives outside the database. Accounts cannot be deleted.
CREATE TABLE idn.emergency_accounts (
    tenant_id uuid NOT NULL,
    account_id uuid NOT NULL,
    username text NOT NULL CHECK (username ~ '^[a-z0-9][a-z0-9._-]{2,63}$'),
    active boolean NOT NULL,
    password_hash text NOT NULL,
    second_factor text NOT NULL,
    last_used_step bigint NOT NULL,
    failed_attempts integer NOT NULL CHECK (failed_attempts >= 0),
    locked_until timestamptz,
    PRIMARY KEY (tenant_id, account_id),
    UNIQUE (tenant_id, username)
);

-- Every attempt to use an emergency account. Rows are only added.
CREATE TABLE idn.emergency_uses (
    tenant_id uuid NOT NULL,
    use_id uuid NOT NULL DEFAULT gen_random_uuid(),
    username text NOT NULL,
    account_id uuid,
    action text NOT NULL,
    outcome text NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (tenant_id, use_id)
);

ALTER TABLE idn.emergency_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.emergency_accounts FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.emergency_accounts
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.emergency_uses ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.emergency_uses FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.emergency_uses
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON idn.emergency_accounts TO idn_app;
GRANT SELECT, INSERT ON idn.emergency_uses TO idn_app;
