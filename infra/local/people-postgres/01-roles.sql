-- Local development only. QA and production roles are provisioned outside this repository.
CREATE ROLE peo_migrator LOGIN PASSWORD 'peo_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE peo_app LOGIN PASSWORD 'peo_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
GRANT USAGE, CREATE ON SCHEMA public TO peo_migrator;
GRANT USAGE ON SCHEMA public TO peo_app;
