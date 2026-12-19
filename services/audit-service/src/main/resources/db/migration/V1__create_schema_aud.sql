-- The application role may use the schema but cannot create objects in it.
-- The record table, its chain and its policies come in the next migrations (MPC-711).
CREATE SCHEMA IF NOT EXISTS aud;
GRANT USAGE ON SCHEMA aud TO aud_app;
