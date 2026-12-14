-- Roles of audit-service in a deployed database; the same grants as
-- infra/local/audit-postgres/01-roles.sql. It can be run again. Read by
-- scripts/qa-audit-database.ps1 and by .github/scripts/deploy-environment.py, which replace the
-- __...__ passwords. Neither role may bypass row security.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'aud_migrator') THEN CREATE ROLE aud_migrator LOGIN; END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'aud_app') THEN CREATE ROLE aud_app LOGIN; END IF;
END $$;
ALTER ROLE aud_migrator PASSWORD '__MIGRATION__';
ALTER ROLE aud_app PASSWORD '__APP__';
GRANT CREATE ON DATABASE aud TO aud_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO aud_migrator;
GRANT USAGE ON SCHEMA public TO aud_app;
SELECT rolname FROM pg_roles WHERE rolname LIKE 'aud%' ORDER BY 1;
