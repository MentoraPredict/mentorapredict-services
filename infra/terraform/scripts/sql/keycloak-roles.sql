-- Role of Keycloak in its deployed database. It can be run again. Read by
-- scripts/qa-keycloak-database.ps1 and by .github/scripts/deploy-environment.py, which replace the
-- __...__ password.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'keycloak') THEN CREATE ROLE keycloak LOGIN; END IF;
END $$;
ALTER ROLE keycloak PASSWORD '__PASSWORD__';
GRANT CONNECT, CREATE ON DATABASE keycloak TO keycloak;
GRANT USAGE, CREATE ON SCHEMA public TO keycloak;
SELECT rolname FROM pg_roles WHERE rolname = 'keycloak';
