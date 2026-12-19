-- The hash of a record covers the hash of the previous one and every column the application can
-- read, so changing any of them, or removing or reordering records, breaks every hash after it.
-- Verification (MPC-715) uses this same function, so there is one definition of the hash.
CREATE FUNCTION aud.record_hash(r aud.audit_record) RETURNS bytea
    LANGUAGE sql STABLE
    SET search_path = pg_catalog, aud
AS $$
    SELECT sha256(
        r.previous_hash
        || convert_to(
            concat_ws(
                E'\x1f',
                r.tenant_id::text,
                r.number::text,
                r.id::text,
                r.kind,
                r.origin,
                r.producer,
                coalesce(r.producer_sequence::text, ''),
                r.actor_type,
                coalesce(r.actor_id::text, ''),
                r.resource_type,
                r.resource_id::text,
                r.purpose,
                r.result,
                to_char(r.occurred_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US'),
                to_char(r.recorded_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US'),
                coalesce(r.changes::text, ''),
                r.details::text,
                r.schema_version::text),
            'UTF8'))
$$;

-- Chains each new record to the previous one of its institution. Whatever number, hash or
-- recording time the caller sends is replaced. A record whose id is already stored is dropped
-- without touching the chain: that is how a repeated delivery is recognised, and the caller sees
-- zero inserted rows. It runs with the rights of the migration role because the application has
-- none on chain_head.
CREATE FUNCTION aud.chain_record() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path = pg_catalog, aud
AS $$
DECLARE
    head aud.chain_head;
BEGIN
    INSERT INTO aud.tenant_registry (tenant_id) VALUES (NEW.tenant_id) ON CONFLICT DO NOTHING;

    INSERT INTO aud.chain_head (tenant_id, last_number, last_hash)
    VALUES (NEW.tenant_id, 0, decode(repeat('00', 32), 'hex'))
    ON CONFLICT (tenant_id) DO NOTHING;

    -- Holds the lock until the end of the transaction, so concurrent writers of this chain wait.
    SELECT * INTO head FROM aud.chain_head WHERE tenant_id = NEW.tenant_id FOR UPDATE;

    IF EXISTS (
        SELECT 1 FROM aud.audit_record WHERE tenant_id = NEW.tenant_id AND id = NEW.id
    ) THEN
        RETURN NULL;
    END IF;

    NEW.number := head.last_number + 1;
    NEW.previous_hash := head.last_hash;
    NEW.recorded_at := clock_timestamp();
    NEW.hash := aud.record_hash(NEW);

    UPDATE aud.chain_head
    SET last_number = NEW.number, last_hash = NEW.hash
    WHERE tenant_id = NEW.tenant_id;
    RETURN NEW;
END
$$;

CREATE TRIGGER chain_record
    BEFORE INSERT ON aud.audit_record
    FOR EACH ROW EXECUTE FUNCTION aud.chain_record();

-- Refuses to change or remove what was recorded, and leaves a line in the database log. The log
-- line survives the rollback that the exception causes; the service also raises an alert when it
-- sees this error (MPC-716).
CREATE FUNCTION aud.reject_change() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = pg_catalog, aud
AS $$
BEGIN
    RAISE LOG 'aud: % of audit records refused (user %, application %)',
        TG_OP, session_user, current_setting('application_name');
    RAISE EXCEPTION 'audit records can only be added'
        USING ERRCODE = 'AUD01', HINT = 'Records are append-only (HU-AUD-004).';
END
$$;

CREATE TRIGGER refuse_update_delete
    BEFORE UPDATE OR DELETE ON aud.audit_record
    FOR EACH ROW EXECUTE FUNCTION aud.reject_change();

CREATE TRIGGER refuse_truncate
    BEFORE TRUNCATE ON aud.audit_record
    FOR EACH STATEMENT EXECUTE FUNCTION aud.reject_change();
