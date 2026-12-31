-- Explicit rollback of V1__asg.sql.
--
-- Flyway Community does not run undo migrations, so this script is applied by hand (or by the
-- integration test) on a database that has already been migrated. It drops the whole ASG schema,
-- which also removes the tables, policies, indexes, grants, the rubric sum trigger and the
-- Flyway history table that lives in asg. The schema is left exactly as it was before the
-- migration: it does not exist.
--
--   psql "$DB_MIGRATION_URL" -U svc_migrator -f U1__asg.sql
--
-- It is not part of the Flyway migration locations on purpose: a normal startup must never run it.

DROP SCHEMA IF EXISTS asg CASCADE;
