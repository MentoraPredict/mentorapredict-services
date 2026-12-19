-- The outbox of the institution also carries the changes of its parameters, for the audit trail.
ALTER TABLE ten.event_outbox DROP CONSTRAINT event_outbox_event_type_check;
ALTER TABLE ten.event_outbox
    ADD CONSTRAINT event_outbox_event_type_check
        CHECK (event_type IN ('MODULE_SWITCHED', 'INSTITUTION_REGISTERED', 'PARAMETER_CHANGED'));

-- A module event says which module and whether it is on; the others carry their own payload.
ALTER TABLE ten.event_outbox DROP CONSTRAINT event_outbox_shape;
ALTER TABLE ten.event_outbox
    ADD CONSTRAINT event_outbox_shape CHECK (
        (event_type = 'MODULE_SWITCHED'
            AND module_code IS NOT NULL AND enabled IS NOT NULL AND payload IS NULL)
        OR (event_type IN ('INSTITUTION_REGISTERED', 'PARAMETER_CHANGED')
            AND module_code IS NULL AND enabled IS NULL AND payload IS NOT NULL));
