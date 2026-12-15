-- The application role is provisioned outside Flyway. Preserve existing DELETE and legacy grants.
GRANT SELECT, INSERT, UPDATE ON periodo_academico, nivel_educativo, grado_curso, paralelo_grupo
    TO aca_app;
