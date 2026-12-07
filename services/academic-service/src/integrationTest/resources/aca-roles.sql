-- Isolated Testcontainers roles; these credentials are for tests only.
CREATE ROLE aca_migrator LOGIN PASSWORD 'aca_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE aca_app LOGIN PASSWORD 'aca_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
GRANT USAGE, CREATE ON SCHEMA public TO aca_migrator;
GRANT USAGE ON SCHEMA public TO aca_app;
