ALTER TABLE paralelo_grupo
    ADD COLUMN version bigint NOT NULL DEFAULT 0 CHECK (version >= 0);

CREATE UNIQUE INDEX uq_periodo_activo_por_tenant
    ON periodo_academico (tenant_id)
    WHERE estado = 'ACTIVO';
