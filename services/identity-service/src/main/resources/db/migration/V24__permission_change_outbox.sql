-- Changes of what a user may do, waiting to be announced to the rest of the system
-- (EVT-IDN-PermisosModificados). The row is written in the transaction that changes the roles.
CREATE TABLE idn.permission_change_outbox (
    tenant_id uuid NOT NULL,
    event_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role text NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at timestamptz,
    PRIMARY KEY (tenant_id, event_id),
    FOREIGN KEY (tenant_id, user_id) REFERENCES idn.institution_users (tenant_id, user_id)
);

CREATE INDEX permission_changes_unpublished
    ON idn.permission_change_outbox (tenant_id, occurred_at, event_id)
    WHERE published_at IS NULL;

ALTER TABLE idn.permission_change_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.permission_change_outbox FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON idn.permission_change_outbox
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.permission_change_outbox TO idn_app;
GRANT UPDATE (published_at) ON idn.permission_change_outbox TO idn_app;
