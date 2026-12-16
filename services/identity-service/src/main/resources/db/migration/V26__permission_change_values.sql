-- What a change of permissions was, for the audit trail: the effect of a direct permission, the value
-- before and after, and who made it. Rows written before this migration keep them empty.
ALTER TABLE idn.permission_change_outbox
    ADD COLUMN effect text CHECK (effect IN ('GRANT', 'DENY')),
    ADD COLUMN value_before text,
    ADD COLUMN value_after text,
    ADD COLUMN actor_id uuid;
