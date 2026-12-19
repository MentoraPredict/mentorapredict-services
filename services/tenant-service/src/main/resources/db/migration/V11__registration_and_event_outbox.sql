-- Registration of the institution (HU-TEN-001). An institution exists from the installation with
-- only a name; it is registered when its data is complete, and that happens once. registered_at is
-- written by the application at that moment and only while it is still empty.
ALTER TABLE ten.institution ADD COLUMN registered_at timestamptz;

-- The outbox of module changes also carries the registration, so it becomes the outbox of the
-- events of the institution. The policy, the grants and the primary key follow the table.
ALTER TABLE ten.module_outbox RENAME TO event_outbox;
ALTER INDEX ten.module_outbox_pending RENAME TO event_outbox_pending;

ALTER TABLE ten.event_outbox
    ADD COLUMN event_type text NOT NULL DEFAULT 'MODULE_SWITCHED'
        CHECK (event_type IN ('MODULE_SWITCHED', 'INSTITUTION_REGISTERED')),
    ADD COLUMN payload jsonb,
    ALTER COLUMN module_code DROP NOT NULL,
    ALTER COLUMN enabled DROP NOT NULL;

ALTER TABLE ten.event_outbox ALTER COLUMN event_type DROP DEFAULT;

-- A module event says which module and whether it is on; a registration carries its own payload.
ALTER TABLE ten.event_outbox
    ADD CONSTRAINT event_outbox_shape CHECK (
        (event_type = 'MODULE_SWITCHED'
            AND module_code IS NOT NULL AND enabled IS NOT NULL AND payload IS NULL)
        OR (event_type = 'INSTITUTION_REGISTERED'
            AND module_code IS NULL AND enabled IS NULL AND payload IS NOT NULL));
