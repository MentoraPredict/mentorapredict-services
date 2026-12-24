-- Evidence bytes are uploaded directly by clients to private S3 storage.
CREATE TABLE attendance_justification (
  tenant_id uuid NOT NULL,
  id uuid NOT NULL,
  attendance_record_id uuid NOT NULL,
  representative_id uuid NOT NULL,
  reason varchar(2000) NOT NULL CHECK (length(trim(reason)) > 0),
  evidence_object_key varchar(1024) NOT NULL CHECK (length(trim(evidence_object_key)) > 0),
  status varchar(16) NOT NULL CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED')),
  requested_at timestamptz NOT NULL,
  reviewer_id uuid,
  reviewed_at timestamptz,
  rejection_reason varchar(1000),
  PRIMARY KEY (tenant_id, id),
  FOREIGN KEY (tenant_id, attendance_record_id) REFERENCES registro_asistencia (tenant_id, id),
  CONSTRAINT uq_justification_attendance UNIQUE (tenant_id, attendance_record_id),
  CONSTRAINT ck_justification_decision CHECK (
    (status = 'REQUESTED' AND reviewer_id IS NULL AND reviewed_at IS NULL AND rejection_reason IS NULL)
    OR (status = 'APPROVED' AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL AND rejection_reason IS NULL)
    OR (status = 'REJECTED' AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL
        AND rejection_reason IS NOT NULL AND length(trim(rejection_reason)) > 0)
  )
);
CREATE INDEX ix_justification_pending ON attendance_justification (tenant_id, status, requested_at);
CREATE TABLE justification_audit (
  tenant_id uuid NOT NULL,
  id uuid NOT NULL,
  justification_id uuid,
  actor_id uuid NOT NULL,
  action varchar(80) NOT NULL,
  occurred_at timestamptz NOT NULL,
  details jsonb NOT NULL DEFAULT '{}'::jsonb,
  PRIMARY KEY (tenant_id, id),
  FOREIGN KEY (tenant_id, justification_id) REFERENCES attendance_justification (tenant_id, id)
);
CREATE INDEX ix_justification_audit_history
  ON justification_audit (tenant_id, justification_id, occurred_at);
DO $$
DECLARE table_name text;
BEGIN
  FOREACH table_name IN ARRAY ARRAY['attendance_justification', 'justification_audit']
  LOOP
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', table_name);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', table_name);
    EXECUTE format(
      'CREATE POLICY tenant_isolation ON %I USING (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid) WITH CHECK (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)',
      table_name
    );
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON %I TO ${runtimeRole}', table_name);
  END LOOP;
END $$;
