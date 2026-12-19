-- Roles of tenant-service in a deployed database; the same grants as
-- infra/local/tenant-postgres/01-roles.sql. It can be run again. Read by
-- scripts/qa-tenant-database.ps1 and by .github/scripts/deploy-environment.py, which replace the
-- __...__ passwords. Neither role may bypass row security.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ten_migrator') THEN CREATE ROLE ten_migrator LOGIN; END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ten_app') THEN CREATE ROLE ten_app LOGIN; END IF;
END $$;
ALTER ROLE ten_migrator PASSWORD '__MIGRATION__';
ALTER ROLE ten_app PASSWORD '__APP__';
GRANT CREATE ON DATABASE ten TO ten_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO ten_migrator;
GRANT USAGE ON SCHEMA public TO ten_app;
SELECT rolname FROM pg_roles WHERE rolname LIKE 'ten%' ORDER BY 1;
