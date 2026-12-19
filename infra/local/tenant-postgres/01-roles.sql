-- Local development and Testcontainers only. Never reuse these passwords elsewhere.
CREATE ROLE ten_migrator LOGIN PASSWORD 'ten_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE ten_app LOGIN PASSWORD 'ten_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
GRANT CREATE ON DATABASE tenant TO ten_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO ten_migrator;
GRANT USAGE ON SCHEMA public TO ten_app;
