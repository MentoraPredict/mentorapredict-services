-- An institution never loses its last emergency administrator: the only active account cannot be
-- disabled or deleted, whoever tries it. Without it nobody could sign in once the external access
-- methods fail.
CREATE FUNCTION idn.keep_last_emergency_administrator() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.active AND (TG_OP = 'DELETE' OR NOT NEW.active) THEN
        -- One change at a time per institution, so two of them cannot remove the last two at once.
        PERFORM pg_advisory_xact_lock(hashtextextended('idn:last-emergency:' || OLD.tenant_id, 0));
        IF NOT EXISTS (
            SELECT 1 FROM idn.emergency_accounts
            WHERE tenant_id = OLD.tenant_id AND account_id <> OLD.account_id AND active
        ) THEN
            RAISE EXCEPTION 'The last emergency administrator cannot be disabled or deleted'
                USING ERRCODE = 'restrict_violation';
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER keep_last_emergency_administrator
    BEFORE UPDATE OR DELETE ON idn.emergency_accounts
    FOR EACH ROW EXECUTE FUNCTION idn.keep_last_emergency_administrator();
