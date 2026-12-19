-- The records of access and of change. Rows are only added: V3 makes the database refuse any
-- update or delete, and numbers and hashes the chain of each institution.
--
-- Only identifiers and metadata are stored, never the value of a personal field. details holds the
-- data that changes from one source to another and schema_version says which shape it has.
CREATE TABLE aud.audit_record (
    tenant_id         uuid        NOT NULL,
    -- Position in the chain of the institution, from 1 and without gaps. Set by the database.
    number            bigint      NOT NULL,
    -- The id of the event that produced the record, so a repeated delivery is recognised.
    id                uuid        NOT NULL,
    kind              text        NOT NULL,
    origin            text        NOT NULL,
    producer          text        NOT NULL,
    -- Number of the record among those the producer published for this institution. Only the
    -- records the producer reports carry one.
    producer_sequence bigint,
    actor_type        text        NOT NULL,
    actor_id          uuid,
    resource_type     text        NOT NULL,
    resource_id       uuid        NOT NULL,
    purpose           text        NOT NULL,
    result            text        NOT NULL,
    occurred_at       timestamptz NOT NULL,
    -- Set by the database.
    recorded_at       timestamptz NOT NULL,
    changes           jsonb,
    details           jsonb       NOT NULL DEFAULT '{}'::jsonb,
    schema_version    integer     NOT NULL DEFAULT 1,
    -- Set by the database: the hash of the previous record and the hash of this one.
    previous_hash     bytea       NOT NULL,
    hash              bytea       NOT NULL,
    PRIMARY KEY (tenant_id, number),
    UNIQUE (tenant_id, id),
    -- The text fields never hold the character that separates them when the hash is computed.
    CONSTRAINT code_format CHECK (
        producer      ~ '^[A-Za-z0-9_.:-]{1,64}$'
        AND resource_type ~ '^[A-Za-z0-9_.:-]{1,64}$'
        AND purpose       ~ '^[A-Za-z0-9_.:-]{1,64}$'
    ),
    CONSTRAINT kind_values CHECK (kind IN ('ACCESS', 'CHANGE')),
    CONSTRAINT origin_values CHECK (origin IN ('REPORTED', 'DERIVED')),
    CONSTRAINT actor_type_values CHECK (actor_type IN ('USER', 'SERVICE', 'SYSTEM')),
    CONSTRAINT result_values CHECK (result IN ('ALLOWED', 'DENIED')),
    CONSTRAINT actor_present CHECK ((actor_type = 'SYSTEM') = (actor_id IS NULL)),
    CONSTRAINT sequence_of_reported CHECK ((origin = 'REPORTED') = (producer_sequence IS NOT NULL)),
    CONSTRAINT changes_only_in_changes CHECK (
        changes IS NULL OR (kind = 'CHANGE' AND jsonb_typeof(changes) = 'array')
    ),
    CONSTRAINT details_is_object CHECK (jsonb_typeof(details) = 'object'),
    CONSTRAINT schema_version_positive CHECK (schema_version >= 1),
    CONSTRAINT hash_length CHECK (octet_length(previous_hash) = 32 AND octet_length(hash) = 32)
);

CREATE INDEX audit_record_by_time ON aud.audit_record (tenant_id, occurred_at DESC);
CREATE INDEX audit_record_by_actor ON aud.audit_record (tenant_id, actor_id, occurred_at DESC)
    WHERE actor_id IS NOT NULL;
CREATE INDEX audit_record_by_resource
    ON aud.audit_record (tenant_id, resource_type, resource_id, occurred_at DESC);
-- Finds the gaps in what each producer published.
CREATE INDEX audit_record_by_producer
    ON aud.audit_record (tenant_id, producer, producer_sequence)
    WHERE producer_sequence IS NOT NULL;

-- The last record of each chain. The insert trigger locks this row, so the records of one
-- institution are written one at a time and their numbers never skip.
CREATE TABLE aud.chain_head (
    tenant_id   uuid   PRIMARY KEY,
    last_number bigint NOT NULL,
    last_hash   bytea  NOT NULL CHECK (octet_length(last_hash) = 32)
);

-- The institutions that have records. It holds no data about people, so it has no row-level
-- security: the jobs that seal the chains and look for anomalies need to know which chains exist
-- before they can enter one.
CREATE TABLE aud.tenant_registry (
    tenant_id     uuid        PRIMARY KEY,
    first_seen_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

ALTER TABLE aud.audit_record ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.audit_record FORCE ROW LEVEL SECURITY;
ALTER TABLE aud.chain_head ENABLE ROW LEVEL SECURITY;
ALTER TABLE aud.chain_head FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON aud.audit_record
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);
CREATE POLICY tenant_isolation ON aud.chain_head
    USING (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = nullif(current_setting('app.tenant_id', true), '')::uuid);

-- The application can read and add records. It has no right to update or delete them, and it never
-- touches chain_head: the insert trigger does, with the rights of the migration role.
GRANT SELECT, INSERT ON aud.audit_record TO aud_app;
GRANT SELECT ON aud.tenant_registry TO aud_app;
