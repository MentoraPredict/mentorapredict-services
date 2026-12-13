-- Explicit rollback of V3__aul_api.sql.
--
-- It removes the idempotency ledger, the relay routing table and the correlation column. The
-- classroom, membership, outbox and inbox data of V1 and V2 stay in place.
--
--   psql "$DB_MIGRATION_URL" -U svc_migrator -f U3__aul_api.sql
--
-- It is not part of the Flyway migration locations on purpose: a normal startup must never run it.

DROP TABLE IF EXISTS aul.idempotencia;
DROP TABLE IF EXISTS aul.outbox_tenant;

ALTER TABLE aul.outbox DROP CONSTRAINT IF EXISTS ck_outbox_correlation;
ALTER TABLE aul.outbox DROP COLUMN IF EXISTS correlation_id;
