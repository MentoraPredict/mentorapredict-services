ALTER TABLE idn.account_invitations
    ADD COLUMN next_attempt_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX account_invitations_due
    ON idn.account_invitations (tenant_id, next_attempt_at, person_id)
    WHERE sent_at IS NULL;

GRANT UPDATE (next_attempt_at) ON idn.account_invitations TO idn_app;
