\set ON_ERROR_STOP on
\getenv app_password MPC573_APP_PASSWORD
\getenv migrator_password MPC573_MIGRATOR_PASSWORD

-- Fails before mutation if either password is empty or an existing role is privileged.
SELECT 1 / ((length(:'app_password') > 0 AND length(:'migrator_password') > 0)::integer);
SELECT 1 / ((NOT EXISTS (
  SELECT 1 FROM pg_roles WHERE rolname IN (:'app_role', :'migrator_role')
    AND (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls OR NOT rolcanlogin)
))::integer);
SELECT 1 / ((NOT EXISTS (
  SELECT 1 FROM pg_auth_members m JOIN pg_roles r ON r.oid=m.member
  WHERE r.rolname IN (:'app_role', :'migrator_role')
))::integer);
SELECT format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L', :'app_role', :'app_password')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_role') \gexec
SELECT format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L', :'migrator_role', :'migrator_password')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'migrator_role') \gexec

-- Refuse to claim an existing database owned by somebody else.
SELECT 1 / ((NOT EXISTS (SELECT 1 FROM pg_database d JOIN pg_roles r ON r.oid=d.datdba
 WHERE d.datname=:'db_name' AND r.rolname<>:'migrator_role'))::integer);
SELECT format('CREATE DATABASE %I OWNER %I', :'db_name', :'migrator_role')
 WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname=:'db_name') \gexec
SELECT format('REVOKE ALL ON DATABASE %I FROM PUBLIC', :'db_name') \gexec
SELECT format('GRANT CONNECT ON DATABASE %I TO %I, %I', :'db_name', :'app_role', :'migrator_role') \gexec
\connect :db_name
-- Do not take over a schema explicitly owned by an unrelated role.
SELECT 1 / ((NOT EXISTS (SELECT 1 FROM pg_namespace n JOIN pg_roles r ON r.oid=n.nspowner
 WHERE n.nspname='public' AND r.rolname NOT IN (:'migrator_role','pg_database_owner')))::integer);
SELECT format('ALTER SCHEMA public OWNER TO %I', :'migrator_role') \gexec
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
SELECT format('GRANT USAGE ON SCHEMA public TO %I', :'app_role') \gexec
-- Table and sequence privileges are explicitly granted by each service's migrations.
