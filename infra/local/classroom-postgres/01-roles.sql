-- Database roles for the classroom-service integration tests and jOOQ generation.
--
-- The Testcontainers database is created with the name "classroom", so the script can grant
-- CREATE on that database to the migration role. It is the same pair of roles and passwords as
-- infra/local/sample-postgres/01-roles.sql; only the database-level grant is specific to AUL
-- because Flyway creates the "aul" schema and its history table.
--
-- Local tests only. Never reuse these passwords outside a development machine.

CREATE ROLE svc_migrator LOGIN PASSWORD 'svc_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE svc_app LOGIN PASSWORD 'svc_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;

GRANT CREATE ON DATABASE classroom TO svc_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator;
GRANT USAGE ON SCHEMA public TO svc_app;
