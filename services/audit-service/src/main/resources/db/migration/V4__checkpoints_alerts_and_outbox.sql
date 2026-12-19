-- Signed checkpoints: each one covers the records since the previous one and carries the hash of
-- that previous checkpoint, so removing or reordering checkpoints is noticed as well.
CREATE TABLE aud.integrity_checkpoint (
    tenant_id                uuid        NOT NULL,
    number                   bigint      NOT NULL,
    id                       uuid        NOT NULL,
    from_record_number       bigint      NOT NULL,
    to_record_number         bigint      NOT NULL,
    records_hash             bytea       NOT NULL,
    previous_checkpoint_hash bytea       NOT NULL,
    signed_at                timestamptz NOT NULL,
    key_id                   text        NOT NULL,
    signature                bytea       NOT NULL,
    PRIMARY KEY (tenant_id, number),
    UNIQUE (tenant_id, id),
    CONSTRAINT range_order CHECK (from_record_number >= 1 AND from_record_number <= to_record_number),
    CONSTRAINT hash_length CHECK (
        octet_length(records_hash) = 32 AND octet_length(previous_checkpoint_hash) = 32
    )
);

-- Alerts. dedup_key keeps one alert for the same finding when a job finds it again.
CREATE TABLE aud.anomaly_alert (
    tenant_id   uuid        NOT NULL,
    id          uuid        NOT NULL,
    type        text        NOT NULL,
    detected_at timestamptz NOT NULL,
    actor_id    uuid,
    producer    text,
    dedup_key   text        NOT NULL,
    details     jsonb       NOT NULL DEFAULT '{}'::jsonb,
    PRIMARY KEY (tenant_id, id),
    UNIQUE (tenant_id, dedup_key),
    CONSTRAINT type_values CHECK (
        type IN ('UNUSUAL_ACCESS_VOLUME', 'SEQUENCE_GAP', 'SILENT_PRODUCER', 'INTEGRITY_FAILURE')
    ),
    CONSTRAINT details_is_object CHECK (jsonb_typeof(details) = 'object')
);


ALTER TABLE aud.integrity_checkpoint ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.integrity_checkpoint FORCE ROW LEVEL SECURITY;
ALTER TABLE aud.anomaly_alert ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.anomaly_alert FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON aud.integrity_checkpoint
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
CREATE POLICY tenant_isolation ON aud.anomaly_alert
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

-- Checkpoints and alerts are also append-only.
CREATE TRIGGER refuse_update_delete
    BEFORE UPDATE OR DELETE ON aud.integrity_checkpoint
    FOR EACH ROW EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_truncate
    BEFORE TRUNCATE ON aud.integrity_checkpoint
    FOR EACH STATEMENT EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_update_delete
    BEFORE UPDATE OR DELETE ON aud.anomaly_alert
    FOR EACH ROW EXECUTE FUNCTION aud.reject_change();
CREATE TRIGGER refuse_truncate
    BEFORE TRUNCATE ON aud.anomaly_alert
    FOR EACH STATEMENT EXECUTE FUNCTION aud.reject_change();

GRANT SELECT, INSERT ON aud.integrity_checkpoint TO aud_app;
GRANT SELECT, INSERT ON aud.anomaly_alert TO aud_app;

-- Events to publish. The row of an alert and its event are written in the same transaction, and a
-- relay sends the pending ones. It holds identifiers only, so it has no row-level security: the
-- relay does not know the institutions in advance.
CREATE TABLE aud.alert_outbox (
    id           uuid        PRIMARY KEY,
    tenant_id    uuid        NOT NULL,
    kafka_key    text        NOT NULL,
    payload      text        NOT NULL,
    occurred_at  timestamptz NOT NULL,
    published_at timestamptz
);

CREATE INDEX alert_outbox_pending ON aud.alert_outbox (occurred_at) WHERE published_at IS NULL;

GRANT SELECT, INSERT ON aud.alert_outbox TO aud_app;
GRANT UPDATE (published_at) ON aud.alert_outbox TO aud_app;

-- Messages the service could not accept. They keep no payload, so no personal data can get here.
CREATE TABLE aud.rejected_message (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    received_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    source      text        NOT NULL,
    reason      text        NOT NULL
);

GRANT SELECT, INSERT ON aud.rejected_message TO aud_app;
