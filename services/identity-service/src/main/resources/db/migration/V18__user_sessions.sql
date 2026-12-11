-- The sessions identity-service opens. A session is renewed with a token that is replaced on every
-- use; only the SHA-256 of each token is stored, and the used ones are kept to detect that one is
-- presented again.
CREATE TABLE idn.user_sessions (
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    user_id uuid NOT NULL,
    client text NOT NULL CHECK (client IN ('WEB', 'MOBILE')),
    started_at timestamptz NOT NULL,
    idle_until timestamptz NOT NULL,
    ended_at timestamptz,
    PRIMARY KEY (tenant_id, session_id),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

CREATE INDEX user_sessions_open ON idn.user_sessions (tenant_id, user_id) WHERE ended_at IS NULL;
CREATE INDEX user_sessions_ended ON idn.user_sessions (tenant_id, ended_at)
    WHERE ended_at IS NOT NULL;

CREATE TABLE idn.refresh_tokens (
    tenant_id uuid NOT NULL,
    token_hash text NOT NULL CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    session_id uuid NOT NULL,
    used_at timestamptz,
    PRIMARY KEY (tenant_id, token_hash),
    FOREIGN KEY (tenant_id, session_id) REFERENCES idn.user_sessions (tenant_id, session_id)
);

ALTER TABLE idn.user_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.user_sessions FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.user_sessions
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.refresh_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.refresh_tokens FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.refresh_tokens
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.user_sessions, idn.refresh_tokens TO idn_app;
GRANT UPDATE (idle_until, ended_at) ON idn.user_sessions TO idn_app;
GRANT UPDATE (used_at) ON idn.refresh_tokens TO idn_app;
