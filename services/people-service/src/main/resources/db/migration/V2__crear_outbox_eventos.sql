CREATE TABLE outbox_evento (
    id uuid PRIMARY KEY,
    tenant_id uuid NOT NULL,
    topic varchar(160) NOT NULL,
    payload jsonb NOT NULL,
    occurred_at timestamptz NOT NULL,
    published_at timestamptz,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts >= 0)
);

CREATE INDEX idx_outbox_evento_pendiente
    ON outbox_evento (occurred_at, id) WHERE published_at IS NULL;

GRANT SELECT, INSERT, UPDATE ON outbox_evento TO peo_app;
