-- The internal notice of each invitation, queued in RabbitMQ (MPC-596). The invitations that exist
-- already count as noticed: the default fills them without an UPDATE, which the forced row level
-- security would leave without rows. New ones start empty.
ALTER TABLE idn.account_invitations
    ADD COLUMN notice_queued_at timestamptz DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE idn.account_invitations ALTER COLUMN notice_queued_at DROP DEFAULT;

CREATE INDEX account_invitations_unnoticed
    ON idn.account_invitations (tenant_id, requested_at, event_id)
    WHERE notice_queued_at IS NULL AND sent_at IS NULL;

GRANT UPDATE (notice_queued_at) ON idn.account_invitations TO idn_app;
