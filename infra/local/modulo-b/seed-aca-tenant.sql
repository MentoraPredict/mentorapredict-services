BEGIN;
SELECT set_config('app.tenant_id', :'tenant', true);
INSERT INTO periodo_academico (tenant_id,id,codigo,nombre,fecha_inicio,fecha_fin,estado)
VALUES (:'tenant','018f0000-0000-7000-8001-000000000001','LOCAL-2026','Periodo ficticio','2026-01-01','2026-12-31','PLANIFICADO') ON CONFLICT DO NOTHING;
INSERT INTO nivel_educativo (tenant_id,id,codigo,nombre,orden,estado)
VALUES (:'tenant','018f0000-0000-7000-8001-000000000002','LOCAL-NIVEL','Nivel ficticio',1,'ACTIVO') ON CONFLICT DO NOTHING;
INSERT INTO grado_curso (tenant_id,id,nivel_id,codigo,nombre,orden,estado)
VALUES (:'tenant','018f0000-0000-7000-8001-000000000003','018f0000-0000-7000-8001-000000000002','LOCAL-CURSO','Curso ficticio',1,'ACTIVO') ON CONFLICT DO NOTHING;
INSERT INTO paralelo_grupo (tenant_id,id,periodo_id,curso_id,codigo,capacidad,ocupados,estado)
VALUES (:'tenant','018f0000-0000-7000-8001-000000000004','018f0000-0000-7000-8001-000000000001','018f0000-0000-7000-8001-000000000003','A',30,0,'PLANIFICADO') ON CONFLICT DO NOTHING;
COMMIT;
