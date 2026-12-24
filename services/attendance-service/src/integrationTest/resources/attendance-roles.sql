-- Dedicated PostgreSQL roles for ATT integration tests.
-- These credentials are local-only and must never be reused outside tests.
CREATE ROLE svc_migrator LOGIN PASSWORD 'svc_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE svc_app LOGIN PASSWORD 'svc_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;

GRANT CREATE ON DATABASE attendance TO svc_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO svc_migrator;
GRANT USAGE ON SCHEMA public TO svc_app;

-- Flyway creates application tables as svc_migrator. Mirror the production
-- least-privilege application grants for objects created by that role.
ALTER DEFAULT PRIVILEGES FOR ROLE svc_migrator IN SCHEMA public
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO svc_app;
ALTER DEFAULT PRIVILEGES FOR ROLE svc_migrator IN SCHEMA public
  GRANT USAGE, SELECT ON SEQUENCES TO svc_app;
