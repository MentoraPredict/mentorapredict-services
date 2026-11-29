CREATE TABLE idn.known_people (
    tenant_id uuid NOT NULL,
    person_id uuid NOT NULL,
    revision bigint NOT NULL CHECK (revision > 0),
    registered boolean NOT NULL,
    PRIMARY KEY (tenant_id, person_id)
);

CREATE TABLE idn.account_invitations (
    tenant_id uuid NOT NULL,
    person_id uuid NOT NULL,
    sent_at timestamptz,
    PRIMARY KEY (tenant_id, person_id),
    FOREIGN KEY (tenant_id, person_id) REFERENCES idn.institution_users (tenant_id, person_id)
);

CREATE TABLE idn.account_outbox (
    tenant_id uuid NOT NULL,
    person_id uuid NOT NULL,
    event_id uuid NOT NULL,
    account_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at timestamptz,
    PRIMARY KEY (tenant_id, person_id),
    FOREIGN KEY (tenant_id, person_id) REFERENCES idn.institution_users (tenant_id, person_id)
);

ALTER TABLE idn.known_people ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.known_people FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.known_people
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.account_invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.account_invitations FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.account_invitations
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE idn.account_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.account_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.account_outbox
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE ON idn.known_people TO idn_app;
GRANT SELECT, INSERT ON idn.account_invitations, idn.account_outbox TO idn_app;
GRANT UPDATE (sent_at) ON idn.account_invitations TO idn_app;
GRANT UPDATE (published_at) ON idn.account_outbox TO idn_app;
