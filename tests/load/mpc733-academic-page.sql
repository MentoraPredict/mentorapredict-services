\set ON_ERROR_STOP on
\getenv allow_seed MPC573_ALLOW_SEED
-- Explicit local opt-in, tenant from Identity, and the ACA application role.
SELECT 1 / ((:'allow_seed' = 'local' AND current_database() = 'academic'
             AND current_user = 'aca_app' AND :'tenant'::uuid IS NOT NULL)::integer);
BEGIN;
SELECT set_config('app.tenant_id', :'tenant', true);
INSERT INTO periodo_academico (tenant_id, id, codigo, nombre, fecha_inicio, fecha_fin, estado)
VALUES (:'tenant', '018f0000-0000-7000-8001-000000000005', 'MPC733-PAGINA',
        'Periodo sintetico MPC733', '2027-01-01', '2027-12-31', 'PLANIFICADO')
ON CONFLICT DO NOTHING;
-- Fail and roll back on a conflicting ID/code or unexpected values.
SELECT 1 / ((count(*) = 1)::integer) FROM periodo_academico
WHERE tenant_id = :'tenant'::uuid AND id = '018f0000-0000-7000-8001-000000000005'
  AND codigo = 'MPC733-PAGINA' AND nombre = 'Periodo sintetico MPC733'
  AND fecha_inicio = '2027-01-01' AND fecha_fin = '2027-12-31' AND estado = 'PLANIFICADO';
COMMIT;
