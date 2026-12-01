-- Demo data for local development, applied only with the dev profile (spring.flyway.locations
-- includes classpath:db/seed). It contains no real people: the teacher and the students are
-- generic placeholders. Repeatable and idempotent, so it can run on every startup.
--
-- The migration owner is subject to FORCE ROW LEVEL SECURITY, so the seed sets the demo tenant
-- before writing, exactly as the service does for a real request.

SET app.tenant_id = '0190f2b4-0000-7000-8000-000000000001';

INSERT INTO aul.aula (tenant_id, id, anio_lectivo, paralelo_id, asignatura_id, docente_id,
                      nombre, codigo, estado)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000501',
        2026,
        '0190f2b4-0000-7000-8000-000000000301',
        '0190f2b4-0000-7000-8000-000000000401',
        '0190f2b4-0000-7000-8000-000000000101',
        'Matemática 1A',
        'MAT-1A-2026',
        'ACTIVA')
ON CONFLICT DO NOTHING;

INSERT INTO aul.aula (tenant_id, id, anio_lectivo, paralelo_id, asignatura_id, docente_id,
                      nombre, codigo, estado)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000502',
        2026,
        '0190f2b4-0000-7000-8000-000000000302',
        '0190f2b4-0000-7000-8000-000000000401',
        '0190f2b4-0000-7000-8000-000000000101',
        'Matemática 1B',
        'MAT-1B-2026',
        'ACTIVA')
ON CONFLICT DO NOTHING;

INSERT INTO aul.miembro_aula (tenant_id, aula_id, usuario_id, rol, estado)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000501',
        '0190f2b4-0000-7000-8000-000000000101',
        'DOCENTE',
        'ACTIVO'),
       ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000501',
        '0190f2b4-0000-7000-8000-000000000201',
        'ESTUDIANTE',
        'ACTIVO'),
       ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000501',
        '0190f2b4-0000-7000-8000-000000000202',
        'ESTUDIANTE',
        'ACTIVO')
ON CONFLICT DO NOTHING;

INSERT INTO aul.unidad (tenant_id, id, aula_id, titulo, descripcion, orden, inicia_en, termina_en)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000601',
        '0190f2b4-0000-7000-8000-000000000501',
        'Unidad 1: números enteros',
        'Operaciones, orden y problemas con números enteros.',
        1,
        DATE '2026-09-01',
        DATE '2026-10-15')
ON CONFLICT DO NOTHING;

INSERT INTO aul.anuncio (tenant_id, id, aula_id, autor_id, titulo, contenido)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000701',
        '0190f2b4-0000-7000-8000-000000000501',
        '0190f2b4-0000-7000-8000-000000000101',
        'Bienvenidos al aula',
        'Este es un anuncio de ejemplo para el entorno local.')
ON CONFLICT DO NOTHING;

INSERT INTO aul.actividad_calendario (tenant_id, id, aula_id, titulo, tipo, inicio_en, fin_en,
                                     todo_el_dia, creada_por)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000801',
        '0190f2b4-0000-7000-8000-000000000501',
        'Clase de repaso',
        'CLASE',
        TIMESTAMPTZ '2026-09-08 14:00:00-05',
        TIMESTAMPTZ '2026-09-08 15:30:00-05',
        false,
        '0190f2b4-0000-7000-8000-000000000101')
ON CONFLICT DO NOTHING;

INSERT INTO aul.actividad_aula (tenant_id, id, aula_id, unidad_id, titulo, instrucciones, tipo,
                                fecha_entrega, puntaje_maximo, estado)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000901',
        '0190f2b4-0000-7000-8000-000000000501',
        '0190f2b4-0000-7000-8000-000000000601',
        'Ejercicio de números enteros',
        'Resuelve los ejercicios propuestos en clase.',
        'TAREA',
        TIMESTAMPTZ '2026-09-12 23:59:00-05',
        10,
        'PUBLICADA')
ON CONFLICT DO NOTHING;

INSERT INTO aul.enlace_videollamada (tenant_id, id, aula_id, proveedor, url, creado_por, activo)
VALUES ('0190f2b4-0000-7000-8000-000000000001',
        '0190f2b4-0000-7000-8000-000000000a01',
        '0190f2b4-0000-7000-8000-000000000501',
        'OTRO',
        'https://example.test/aul/matematica-1a',
        '0190f2b4-0000-7000-8000-000000000101',
        true)
ON CONFLICT DO NOTHING;

RESET app.tenant_id;
