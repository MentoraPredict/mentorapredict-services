-- Roles of identity-service in a deployed database; the same grants as
-- infra/local/identity-postgres/01-roles.sql. It can be run again. Read by
-- scripts/qa-identity-database.ps1 and by .github/scripts/deploy-environment.py, which replace the
-- __...__ passwords.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'idn_migrator') THEN CREATE ROLE idn_migrator LOGIN; END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'idn_app') THEN CREATE ROLE idn_app LOGIN; END IF;
END $$;
ALTER ROLE idn_migrator PASSWORD '__MIGRATION__';
ALTER ROLE idn_app PASSWORD '__APP__';
GRANT CREATE ON DATABASE identity TO idn_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO idn_migrator;
GRANT USAGE ON SCHEMA public TO idn_app;
SELECT rolname FROM pg_roles WHERE rolname LIKE 'idn%' ORDER BY 1;
