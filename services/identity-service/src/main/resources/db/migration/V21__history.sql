-- What was changed in the records of an institution and the notes people wrote about them. Entries
-- are only added: the application cannot change or remove them. No secrets are stored here.
CREATE TABLE idn.history_entries (
    tenant_id uuid NOT NULL,
    entry_id uuid NOT NULL,
    subject_type text NOT NULL CHECK (subject_type IN ('KEYCLOAK_CONFIGURATION', 'USER')),
    subject_id uuid NOT NULL,
    author_id uuid NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    action text CHECK (action ~ '^[A-Z_]{1,40}$'),
    changes jsonb NOT NULL DEFAULT '[]',
    note text CHECK (char_length(note) BETWEEN 1 AND 2000),
    PRIMARY KEY (tenant_id, entry_id),
    -- An entry is either a change or a note.
    CHECK ((action IS NULL) <> (note IS NULL))
);

CREATE INDEX history_entries_subject
    ON idn.history_entries (tenant_id, subject_type, subject_id, occurred_at DESC);

ALTER TABLE idn.history_entries ENABLE ROW LEVEL SECURITY;
ALTER TABLE idn.history_entries FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON idn.history_entries
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON idn.history_entries TO idn_app;
