-- Failures in a row of each local account, and until when it is locked.
ALTER TABLE idn.local_accounts
    ADD COLUMN failed_attempts integer NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0),
    ADD COLUMN locked_until timestamptz;

GRANT UPDATE (failed_attempts, locked_until) ON idn.local_accounts TO idn_app;

-- Every use of a password or of a session of a local account. Rows are only added. The address the
-- attempt came from serves to limit attempts and to audit them.
CREATE TABLE idn.local_sign_ins (
    tenant_id uuid NOT NULL,
    record_id uuid NOT NULL DEFAULT gen_random_uuid(),
    username text,
    user_id uuid,
    action text NOT NULL,
    outcome text NOT NULL,
    source text CHECK (char_length(source) <= 64),
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (tenant_id, record_id)
);

CREATE INDEX local_sign_ins_failures
    ON idn.local_sign_ins (tenant_id, source, occurred_at)
    WHERE outcome IN ('REFUSED', 'LOCKED');

ALTER TABLE idn.local_sign_ins ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.local_sign_ins FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.local_sign_ins
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.local_sign_ins TO idn_app;
