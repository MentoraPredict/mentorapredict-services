-- Which access method opened each session and how it authenticated the person. The sessions that
-- already exist were opened with a local password.
ALTER TABLE idn.user_sessions
    ADD COLUMN method text NOT NULL DEFAULT 'LOCAL' CHECK (method IN ('LOCAL', 'KEYCLOAK')),
    ADD COLUMN authentication_methods text NOT NULL DEFAULT 'pwd'
        CHECK (char_length(authentication_methods) BETWEEN 1 AND 100);

-- Sign-ins sent to the page of a provider and waiting for the person to come back. Only the hash of
-- the random state is stored. A row is removed when it is used, so it works once.
CREATE TABLE idn.redirect_sign_ins (
    tenant_id uuid NOT NULL,
    state_hash text NOT NULL CHECK (state_hash ~ '^[0-9a-f]{64}$'),
    method_id uuid NOT NULL,
    client text NOT NULL CHECK (client IN ('WEB', 'MOBILE')),
    return_to text NOT NULL CHECK (char_length(return_to) <= 500),
    code_challenge text NOT NULL CHECK (char_length(code_challenge) = 43),
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, state_hash)
);

-- One-time codes waiting for the application to exchange them for a session.
CREATE TABLE idn.sign_in_codes (
    tenant_id uuid NOT NULL,
    code_hash text NOT NULL CHECK (code_hash ~ '^[0-9a-f]{64}$'),
    user_id uuid NOT NULL,
    client text NOT NULL CHECK (client IN ('WEB', 'MOBILE')),
    code_challenge text NOT NULL CHECK (char_length(code_challenge) = 43),
    method text NOT NULL CHECK (method IN ('LOCAL', 'KEYCLOAK')),
    authentication_methods text NOT NULL
        CHECK (char_length(authentication_methods) BETWEEN 1 AND 100),
    expires_at timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, code_hash),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

ALTER TABLE idn.redirect_sign_ins ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.redirect_sign_ins FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.redirect_sign_ins
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.sign_in_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.sign_in_codes FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.sign_in_codes
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, DELETE ON idn.redirect_sign_ins, idn.sign_in_codes TO idn_app;
