\set ON_ERROR_STOP on
-- Run as aca_app after seed-aca.sql. All attempted writes are rolled back.
BEGIN;
SELECT set_config('app.tenant_id','018f0000-0000-7000-8000-000000000001',true);
DO $$
DECLARE n integer;
BEGIN
  SELECT count(*) INTO n FROM periodo_academico;
  IF n <> 1 THEN RAISE EXCEPTION 'tenant A visibility: %', n; END IF;
  UPDATE periodo_academico SET nombre='no debe actualizarse'
    WHERE tenant_id='018f0000-0000-7000-8000-000000000002';
  GET DIAGNOSTICS n = ROW_COUNT;
  IF n <> 0 THEN RAISE EXCEPTION 'cross-tenant update'; END IF;
  BEGIN
    INSERT INTO periodo_academico VALUES ('018f0000-0000-7000-8000-000000000002',
      '018f0000-0000-7000-8001-000000000099','LOCAL-NEG','Negativo','2026-01-01','2026-12-31','PLANIFICADO');
    RAISE EXCEPTION 'cross-tenant insert unexpectedly succeeded';
  EXCEPTION WHEN insufficient_privilege THEN
    RAISE NOTICE 'cross-tenant insert denied: %', SQLSTATE;
  END;
END $$;
ROLLBACK;
SELECT set_config('app.tenant_id','',false);
DO $$ BEGIN
  IF (SELECT count(*) FROM periodo_academico) <> 0 THEN RAISE EXCEPTION 'missing context leaks rows'; END IF;
END $$;
BEGIN;
SELECT set_config('app.tenant_id','018f0000-0000-7000-8000-000000000002',true);
DO $$ BEGIN
  IF (SELECT count(*) FROM periodo_academico) <> 1 THEN RAISE EXCEPTION 'tenant B visibility'; END IF;
END $$;
INSERT INTO nivel_educativo VALUES ('018f0000-0000-7000-8000-000000000002',
 '018f0000-0000-7000-8001-000000000095','LOCAL-RLS-NIVEL','Nivel temporal',95,'ACTIVO');
INSERT INTO grado_curso VALUES ('018f0000-0000-7000-8000-000000000002',
 '018f0000-0000-7000-8001-000000000096','018f0000-0000-7000-8001-000000000095',
 'LOCAL-RLS-CURSO','Curso temporal',95,'ACTIVO');
SELECT set_config('app.tenant_id','018f0000-0000-7000-8000-000000000001',true);
DO $$ BEGIN
  BEGIN
    INSERT INTO paralelo_grupo (tenant_id,id,periodo_id,curso_id,codigo,capacidad,ocupados,estado)
    VALUES ('018f0000-0000-7000-8000-000000000001','018f0000-0000-7000-8001-000000000097',
      '018f0000-0000-7000-8001-000000000001','018f0000-0000-7000-8001-000000000096',
      'LOCAL-RLS',1,0,'PLANIFICADO');
    RAISE EXCEPTION 'cross-tenant reference unexpectedly succeeded';
  EXCEPTION WHEN foreign_key_violation THEN
    RAISE NOTICE 'cross-tenant reference denied: %', SQLSTATE;
  END;
END $$;
ROLLBACK;
SELECT 'PASS RLS visibility, update, insert, missing context and cross-tenant reference' AS result;
