\set ON_ERROR_STOP on
-- Run as aca_migrator only after the ACA migrations have succeeded.
-- Deliberately excludes Flyway history and any future tables.
GRANT SELECT, INSERT, UPDATE, DELETE ON periodo_academico, nivel_educativo, grado_curso, paralelo_grupo TO aca_app;
