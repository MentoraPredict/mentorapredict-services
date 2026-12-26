-- Explicit rollback of V1__cnt.sql.
--
-- Flyway Community does not run undo migrations, so this script is applied by hand (or by the
-- integration test) on a database that has already been migrated. It drops the whole CNT schema,
-- which also removes the tables, policies, indexes, grants, the append-only trigger and the
-- Flyway history table that lives in cnt. The schema is left exactly as it was before the
-- migration: it does not exist.
--
--   psql "$DB_MIGRATION_URL" -U svc_migrator -f U1__cnt.sql
--
-- It is not part of the Flyway migration locations on purpose: a normal startup must never run it.

DROP SCHEMA IF EXISTS cnt CASCADE;
