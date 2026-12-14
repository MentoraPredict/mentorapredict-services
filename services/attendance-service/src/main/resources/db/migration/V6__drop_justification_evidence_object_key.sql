-- MPC-643: attendance-service no longer stores a private-bucket object key.
-- Evidence always travels as the file-service identifier (evidence_file_id). The legacy column
-- is dropped after removing the constraint that referenced it in V5. V2 and V5 stay untouched.

ALTER TABLE attendance_justification
    DROP CONSTRAINT IF EXISTS ck_justification_evidence;

ALTER TABLE attendance_justification
    DROP COLUMN IF EXISTS evidence_object_key;
