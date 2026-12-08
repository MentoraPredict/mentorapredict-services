-- Explicit rollback of V2__aul_proyecciones.sql.
--
-- It removes only the projection tables and the visible-name column; V1 and its data stay in
-- place. Flyway Community does not run undo migrations, so this script is applied by hand on a
-- database that has already been migrated with V2.
--
--   psql "$DB_MIGRATION_URL" -U svc_migrator -f U2__aul_proyecciones.sql
--
-- It is not part of the Flyway migration locations on purpose: a normal startup must never run it.

DROP TABLE IF EXISTS aul.horario_local;
DROP TABLE IF EXISTS aul.representante_estudiante;
DROP TABLE IF EXISTS aul.paralelo_local;
DROP TABLE IF EXISTS aul.periodo_local;
DROP TABLE IF EXISTS aul.docente_aula;
DROP TABLE IF EXISTS aul.estudiante_paralelo_local;
DROP TABLE IF EXISTS aul.persona_local;

ALTER TABLE aul.miembro_aula DROP CONSTRAINT IF EXISTS ck_miembro_aula_nombre;
ALTER TABLE aul.miembro_aula DROP COLUMN IF EXISTS nombre_visible;
