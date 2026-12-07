ALTER TABLE idn.account_invitations
    ADD COLUMN event_id uuid NOT NULL DEFAULT gen_random_uuid(),
    ADD COLUMN requested_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN published_at timestamptz;

ALTER TABLE idn.account_invitations ADD CONSTRAINT account_invitation_event_id_unique UNIQUE (event_id);
CREATE INDEX account_invitations_unpublished
    ON idn.account_invitations (tenant_id, requested_at, event_id)
    WHERE published_at IS NULL AND sent_at IS NULL;
GRANT UPDATE (published_at) ON idn.account_invitations TO idn_app;
