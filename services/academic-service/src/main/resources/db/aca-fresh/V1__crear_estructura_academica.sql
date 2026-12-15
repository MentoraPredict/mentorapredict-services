CREATE TABLE periodo_academico (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    codigo         varchar(64) NOT NULL CHECK (codigo = upper(btrim(codigo)) AND btrim(codigo) <> ''),
    nombre         varchar(160) NOT NULL CHECK (btrim(nombre) <> ''),
    fecha_inicio   date        NOT NULL,
    fecha_fin      date        NOT NULL,
    estado         varchar(16) NOT NULL CHECK (estado IN ('PLANIFICADO', 'ACTIVO', 'CERRADO', 'ANULADO')),
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT uq_periodo_codigo UNIQUE (tenant_id, codigo),
    CONSTRAINT ck_periodo_fechas CHECK (fecha_fin >= fecha_inicio)
);

CREATE TABLE nivel_educativo (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    codigo         varchar(64) NOT NULL CHECK (codigo = upper(btrim(codigo)) AND btrim(codigo) <> ''),
    nombre         varchar(160) NOT NULL CHECK (btrim(nombre) <> ''),
    orden          integer     NOT NULL CHECK (orden > 0),
    estado         varchar(16) NOT NULL CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT uq_nivel_codigo UNIQUE (tenant_id, codigo),
    CONSTRAINT uq_nivel_orden UNIQUE (tenant_id, orden)
);

CREATE TABLE grado_curso (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    nivel_id       uuid        NOT NULL,
    codigo         varchar(64) NOT NULL CHECK (codigo = upper(btrim(codigo)) AND btrim(codigo) <> ''),
    nombre         varchar(160) NOT NULL CHECK (btrim(nombre) <> ''),
    orden          integer     NOT NULL CHECK (orden > 0),
    estado         varchar(16) NOT NULL CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_curso_nivel FOREIGN KEY (tenant_id, nivel_id)
        REFERENCES nivel_educativo (tenant_id, id),
    CONSTRAINT uq_curso_codigo UNIQUE (tenant_id, nivel_id, codigo),
    CONSTRAINT uq_curso_orden UNIQUE (tenant_id, nivel_id, orden)
);

CREATE TABLE paralelo_grupo (
    tenant_id      uuid        NOT NULL,
    id             uuid        NOT NULL,
    periodo_id     uuid        NOT NULL,
    curso_id       uuid        NOT NULL,
    codigo         varchar(64) NOT NULL CHECK (codigo = upper(btrim(codigo)) AND btrim(codigo) <> ''),
    capacidad      integer     NOT NULL CHECK (capacidad > 0),
    ocupados       integer     NOT NULL DEFAULT 0 CHECK (ocupados >= 0 AND ocupados <= capacidad),
    estado         varchar(16) NOT NULL CHECK (estado IN ('PLANIFICADO', 'ABIERTO', 'CERRADO')),
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_grupo_periodo FOREIGN KEY (tenant_id, periodo_id)
        REFERENCES periodo_academico (tenant_id, id),
    CONSTRAINT fk_grupo_curso FOREIGN KEY (tenant_id, curso_id)
        REFERENCES grado_curso (tenant_id, id),
    CONSTRAINT uq_grupo_codigo UNIQUE (tenant_id, periodo_id, curso_id, codigo)
);

CREATE INDEX ix_periodo_tenant_estado ON periodo_academico (tenant_id, estado, fecha_inicio, fecha_fin);
CREATE INDEX ix_curso_tenant_nivel ON grado_curso (tenant_id, nivel_id, orden);
CREATE INDEX ix_grupo_tenant_periodo ON paralelo_grupo (tenant_id, periodo_id, estado);
CREATE INDEX ix_grupo_tenant_curso ON paralelo_grupo (tenant_id, curso_id);

ALTER TABLE periodo_academico ENABLE ROW LEVEL SECURITY;
ALTER TABLE periodo_academico FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_tenant ON periodo_academico
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON periodo_academico TO aca_app;

ALTER TABLE nivel_educativo ENABLE ROW LEVEL SECURITY;
ALTER TABLE nivel_educativo FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_tenant ON nivel_educativo
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON nivel_educativo TO aca_app;

ALTER TABLE grado_curso ENABLE ROW LEVEL SECURITY;
ALTER TABLE grado_curso FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_tenant ON grado_curso
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON grado_curso TO aca_app;

ALTER TABLE paralelo_grupo ENABLE ROW LEVEL SECURITY;
ALTER TABLE paralelo_grupo FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_tenant ON paralelo_grupo
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
GRANT SELECT, INSERT, UPDATE, DELETE ON paralelo_grupo TO aca_app;
