\set ON_ERROR_STOP on
\getenv allow_seed MPC573_ALLOW_SEED
-- Explicit opt-in, application role and known local database required.
SELECT 1 / ((:'allow_seed' = 'local' AND current_database() = 'academic' AND current_user = 'aca_app')::integer);
\set tenant '018f0000-0000-7000-8000-000000000001'
\ir seed-aca-tenant.sql
\set tenant '018f0000-0000-7000-8000-000000000002'
\ir seed-aca-tenant.sql
