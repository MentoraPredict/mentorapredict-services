-- Local development and Testcontainers only. Never reuse these passwords elsewhere.
CREATE ROLE aud_migrator LOGIN PASSWORD 'aud_migrator' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE aud_app LOGIN PASSWORD 'aud_app' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
GRANT CREATE ON DATABASE audit TO aud_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO aud_migrator;
GRANT USAGE ON SCHEMA public TO aud_app;
