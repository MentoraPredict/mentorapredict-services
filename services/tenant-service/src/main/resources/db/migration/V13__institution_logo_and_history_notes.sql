-- The logo of the institution: an https address or a small image.
ALTER TABLE ten.institution
    ADD COLUMN logo text CHECK (char_length(logo) BETWEEN 1 AND 200000);

-- Notes people write in the history of the institution and of each module. Like the changes, they
-- are only added. A module note names the module; one of the institution names 'INSTITUTION'.
CREATE TABLE ten.history_note (
    tenant_id uuid NOT NULL,
    note_id uuid NOT NULL,
    subject text NOT NULL CHECK (subject = 'INSTITUTION' OR subject ~ '^MOD-[0-9]{2}$'),
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    author_id uuid,
    note text NOT NULL CHECK (char_length(note) BETWEEN 1 AND 2000),
    PRIMARY KEY (tenant_id, note_id)
);

CREATE INDEX history_note_by_subject
    ON ten.history_note (tenant_id, subject, occurred_at DESC);

ALTER TABLE ten.history_note ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.history_note FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON ten.history_note
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON ten.history_note TO ten_app;
