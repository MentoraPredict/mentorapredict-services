-- Rollback of V4__aul_contenido.sql (MPC-422, T-S1-04).

DROP TABLE IF EXISTS aul.actividad_tenant;
DROP TABLE IF EXISTS aul.actividad_hora;

DROP INDEX IF EXISTS aul.ix_outbox_topico;

ALTER TABLE aul.outbox DROP CONSTRAINT IF EXISTS ck_outbox_topico;
ALTER TABLE aul.outbox DROP COLUMN IF EXISTS topico;
