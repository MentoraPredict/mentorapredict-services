-- Explicit rollback of V2__saga_archivo.sql.
--
-- Flyway Community does not run undo migrations, so this script is applied by hand (or by the
-- integration test) on a database that has already been migrated. It removes only the upload
-- saga objects added by V2; the V1 CNT tables stay untouched.
--
--   psql "$DB_MIGRATION_URL" -U svc_migrator -f U2__saga_archivo.sql
--
-- It is not part of the Flyway migration locations on purpose: a normal startup must never run it.

DROP TABLE IF EXISTS cnt.saga_archivo;
DROP TABLE IF EXISTS cnt.saga_archivo_tenant;
