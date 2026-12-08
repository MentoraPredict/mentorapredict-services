-- Local Module C seeds: one institution, one teacher, three classrooms, forty students and their
-- enrollments. All identifiers are deterministic and all data is fictitious.
--
-- The inserts use ON CONFLICT DO NOTHING, so running the seeds again never duplicates rows. The
-- Flyway history table is the first guard; this is the second one.
--
-- Counts: 1 institution, 3 classrooms, 40 students and 1 teacher. The students are split 14 / 13 /
-- 13 across the three classrooms.

-- The seed runs as svc_migrator, which owns the tables. FORCE ROW LEVEL SECURITY also applies to
-- the owner, so the migration must select the institution of the rows it writes.
SELECT set_config('app.tenant_id', '00000000-0000-4000-8000-000000000001', false);

INSERT INTO institucion (tenant_id, amie, nombre, plan, creada_en)
VALUES (
    '00000000-0000-4000-8000-000000000001',
    '17H00001',
    'Unidad Educativa MentoraPredict',
    'institucional',
    '2026-09-01T00:00:00Z'
)
ON CONFLICT DO NOTHING;

INSERT INTO docente (tenant_id, id, nombres, apellidos, correo)
VALUES (
    '00000000-0000-4000-8000-000000000001',
    '00000000-0000-4000-8000-000000000101',
    'Docente',
    'de Prueba',
    'docente@mentora.local'
)
ON CONFLICT DO NOTHING;

INSERT INTO aula (tenant_id, id, nombre, codigo, periodo, docente_id)
VALUES
    ('00000000-0000-4000-8000-000000000001',
     '00000000-0000-4000-8000-000000000201',
     'Octavo A', 'AUL-8A', '2026-2027',
     '00000000-0000-4000-8000-000000000101'),
    ('00000000-0000-4000-8000-000000000001',
     '00000000-0000-4000-8000-000000000202',
     'Noveno B', 'AUL-9B', '2026-2027',
     '00000000-0000-4000-8000-000000000101'),
    ('00000000-0000-4000-8000-000000000001',
     '00000000-0000-4000-8000-000000000203',
     'Decimo C', 'AUL-10C', '2026-2027',
     '00000000-0000-4000-8000-000000000101')
ON CONFLICT DO NOTHING;

INSERT INTO estudiante (tenant_id, id, nombres, apellidos, correo)
SELECT
    '00000000-0000-4000-8000-000000000001'::uuid,
    ('00000000-0000-4000-8000-0000000003' || lpad(n::text, 2, '0'))::uuid,
    'Estudiante ' || lpad(n::text, 2, '0'),
    'de Prueba',
    'estudiante' || lpad(n::text, 2, '0') || '@mentora.local'
FROM generate_series(1, 40) AS n
ON CONFLICT DO NOTHING;

INSERT INTO matricula (tenant_id, aula_id, estudiante_id, matriculado_en)
SELECT
    '00000000-0000-4000-8000-000000000001'::uuid,
    CASE
        WHEN n <= 14 THEN '00000000-0000-4000-8000-000000000201'::uuid
        WHEN n <= 27 THEN '00000000-0000-4000-8000-000000000202'::uuid
        ELSE '00000000-0000-4000-8000-000000000203'::uuid
    END,
    ('00000000-0000-4000-8000-0000000003' || lpad(n::text, 2, '0'))::uuid,
    '2026-09-01T00:00:00Z'::timestamptz
FROM generate_series(1, 40) AS n
ON CONFLICT DO NOTHING;
