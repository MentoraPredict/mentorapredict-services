-- What was changed in the institution, one row per field. The rows of one change share change_id.
-- Entries are only added: the application cannot change or remove them. author_id is empty when
-- the token does not identify a person.
CREATE TABLE ten.institution_history (
    tenant_id uuid NOT NULL,
    change_id uuid NOT NULL,
    field text NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    author_id uuid,
    subject text NOT NULL CHECK (char_length(subject) BETWEEN 1 AND 60),
    old_value text,
    new_value text,
    PRIMARY KEY (tenant_id, change_id, subject, field)
);

CREATE INDEX institution_history_by_time
    ON ten.institution_history (tenant_id, occurred_at DESC);

ALTER TABLE ten.institution_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.institution_history FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.institution_history
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON ten.institution_history TO ten_app;
