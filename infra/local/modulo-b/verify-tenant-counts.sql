\set ON_ERROR_STOP on
-- Run as the relevant application role; no encrypted contents or personal data are read.
BEGIN READ ONLY;
SELECT set_config('app.tenant_id', :'tenant', true);
SELECT 'persona' AS relation, count(*) FROM persona
UNION ALL SELECT 'perfil_estudiante', count(*) FROM perfil_estudiante
UNION ALL SELECT 'perfil_docente', count(*) FROM perfil_docente
UNION ALL SELECT 'perfil_representante', count(*) FROM perfil_representante;
ROLLBACK;
