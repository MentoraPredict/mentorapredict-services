\set ON_ERROR_STOP on
\getenv allow_seed MPC573_ALLOW_SEED
-- The caller obtains :tenant directly from idn.installation, not from a test fixture.
SELECT 1 / ((:'allow_seed' = 'local' AND current_database() = 'academic'
             AND current_user = 'aca_app' AND :'tenant'::uuid IS NOT NULL)::integer);
