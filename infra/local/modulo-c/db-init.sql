-- Creates the Module C database inside the Module A PostgreSQL instance.
--
-- It is safe to run again: an existing database and schema are left untouched. The roles
-- svc_migrator and svc_app come from infra/local/sample-postgres/01-roles.sql, which Module A
-- creates only when its data volume is new. If they are missing, recreate the Module A database
-- with `docker compose down -v` before running the seeds.

SELECT 'CREATE DATABASE modulo_c'
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'modulo_c')
\gexec

\connect modulo_c

-- Flyway connects as svc_migrator and needs to create its history table and the seed tables.
ALTER SCHEMA public OWNER TO svc_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator;

-- Each Module C service owns a schema (for example "aul" in classroom-service) and Flyway
-- creates it. Creating a schema needs CREATE on the database, not only on the public schema.
GRANT CREATE ON DATABASE modulo_c TO svc_migrator;

-- The running services use svc_app. They can read the schema but cannot create objects in it.
GRANT USAGE ON SCHEMA public TO svc_app;
