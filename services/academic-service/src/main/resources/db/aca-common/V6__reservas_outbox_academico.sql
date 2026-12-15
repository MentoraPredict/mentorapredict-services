ALTER TABLE aca_outbox
    ADD COLUMN reservation_id uuid,
    ADD COLUMN reserved_until timestamptz,
    ADD COLUMN retry_after timestamptz NOT NULL DEFAULT '-infinity',
    ADD CONSTRAINT ck_aca_reserva_completa CHECK ((reservation_id IS NULL) = (reserved_until IS NULL));
CREATE INDEX ix_aca_outbox_agregado_pendiente
    ON aca_outbox (tenant_id, aggregate_type, aggregate_id, aggregate_version)
    WHERE published_at IS NULL;
GRANT UPDATE (reservation_id, reserved_until, retry_after, attempts, published_at)
    ON aca_outbox TO aca_app;
