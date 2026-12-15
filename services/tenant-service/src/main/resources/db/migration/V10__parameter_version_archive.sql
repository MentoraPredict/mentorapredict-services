-- A version that was added by mistake can be archived while it has not started. Nothing is updated
-- or removed: the archival is a row of its own that points at the version. An archived version
-- stops counting, so a corrected one can start the same day, and the day alone no longer names a
-- version: each one gets an identifier.
ALTER TABLE ten.parameter_version ADD COLUMN version_id uuid NOT NULL DEFAULT gen_random_uuid();

ALTER TABLE ten.parameter_version DROP CONSTRAINT parameter_version_pkey;
ALTER TABLE ten.parameter_version ADD PRIMARY KEY (tenant_id, version_id);

CREATE INDEX parameter_version_by_day ON ten.parameter_version (tenant_id, code, valid_from);

-- author is empty when the token does not identify a person.
CREATE TABLE ten.parameter_version_archive (
    tenant_id uuid NOT NULL,
    version_id uuid NOT NULL,
    archived_by uuid,
    archived_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (tenant_id, version_id),
    FOREIGN KEY (tenant_id, version_id) REFERENCES ten.parameter_version (tenant_id, version_id)
);

ALTER TABLE ten.parameter_version_archive ENABLE ROW LEVEL SECURITY;
ALTER TABLE ten.parameter_version_archive FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ten.parameter_version_archive
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT ON ten.parameter_version_archive TO ten_app;
