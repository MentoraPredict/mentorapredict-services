-- The application role may use the schema but cannot create objects in it. Tables and their RLS
-- policies are added by the relevant TEN stories.
CREATE SCHEMA IF NOT EXISTS ten;
GRANT USAGE ON SCHEMA ten TO ten_app;
