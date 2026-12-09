-- Up to which moment the sessions of each user of an institution were ended. Tokens issued up to
-- that moment are rejected. No tokens or session identifiers are stored.
CREATE TABLE idn.session_revocations (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    revoked_before timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, user_id),
    FOREIGN KEY (tenant_id, user_id)
        REFERENCES idn.institution_users (tenant_id, keycloak_user_id)
);

-- Revocations waiting to be announced to the rest of the system.
CREATE TABLE idn.session_revocation_outbox (
    tenant_id uuid NOT NULL,
    event_id uuid NOT NULL,
    person_id uuid NOT NULL,
    account_id uuid NOT NULL,
    revoked_before timestamptz NOT NULL,
    published_at timestamptz,
    PRIMARY KEY (tenant_id, event_id),
    FOREIGN KEY (tenant_id, person_id) REFERENCES idn.institution_users (tenant_id, person_id)
);

CREATE INDEX session_revocations_unpublished
    ON idn.session_revocation_outbox (tenant_id, revoked_before, event_id)
    WHERE published_at IS NULL;

ALTER TABLE idn.session_revocations ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.session_revocations FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.session_revocations
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.session_revocation_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.session_revocation_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.session_revocation_outbox
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.session_revocations, idn.session_revocation_outbox TO idn_app;
GRANT UPDATE (revoked_before) ON idn.session_revocations TO idn_app;
GRANT UPDATE (published_at) ON idn.session_revocation_outbox TO idn_app;
