-- Module changes waiting to be told to the other services. A row is written in the same
-- transaction as the change itself, so an event never exists without its change nor the other way
-- around. The application can add rows and mark them published, nothing else.
CREATE TABLE ten.module_outbox (
    tenant_id uuid NOT NULL,
    event_id uuid NOT NULL,
    module_code text NOT NULL CHECK (module_code ~ '^MOD-[0-9]{2}$'),
    enabled boolean NOT NULL,
    occurred_at timestamptz NOT NULL,
    published_at timestamptz,
    PRIMARY KEY (tenant_id, event_id)
);

CREATE INDEX module_outbox_pending
    ON ten.module_outbox (tenant_id, occurred_at, event_id)
    WHERE published_at IS NULL;

ALTER TABLE ten.module_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.module_outbox FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.module_outbox
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON ten.module_outbox TO ten_app;
GRANT UPDATE (published_at) ON ten.module_outbox TO ten_app;
