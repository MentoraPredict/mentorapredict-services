CREATE TABLE persona (
    tenant_id uuid NOT NULL,
    id uuid NOT NULL,
    datos_cifrados bytea NOT NULL,
    estado varchar(16) NOT NULL CHECK (estado IN ('ACTIVA', 'INACTIVA')),
    PRIMARY KEY (tenant_id, id),
    CHECK (octet_length(datos_cifrados) > 0)
);

CREATE TABLE perfil_estudiante (
    tenant_id uuid NOT NULL,
    persona_id uuid NOT NULL,
    codigo_institucional varchar(80) NOT NULL CHECK (btrim(codigo_institucional) <> ''),
    estado varchar(16) NOT NULL CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    PRIMARY KEY (tenant_id, persona_id),
    UNIQUE (tenant_id, codigo_institucional),
    FOREIGN KEY (tenant_id, persona_id) REFERENCES persona (tenant_id, id)
);

CREATE TABLE perfil_docente (
    tenant_id uuid NOT NULL,
    persona_id uuid NOT NULL,
    codigo_institucional varchar(80) NOT NULL CHECK (btrim(codigo_institucional) <> ''),
    estado varchar(16) NOT NULL CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    PRIMARY KEY (tenant_id, persona_id),
    UNIQUE (tenant_id, codigo_institucional),
    FOREIGN KEY (tenant_id, persona_id) REFERENCES persona (tenant_id, id)
);

CREATE TABLE perfil_representante (
    tenant_id uuid NOT NULL,
    persona_id uuid NOT NULL,
    estado varchar(16) NOT NULL CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    PRIMARY KEY (tenant_id, persona_id),
    FOREIGN KEY (tenant_id, persona_id) REFERENCES persona (tenant_id, id)
);

CREATE TABLE vinculo_estudiante_representante (
    tenant_id uuid NOT NULL,
    estudiante_id uuid NOT NULL,
    representante_id uuid NOT NULL,
    tipo varchar(20) NOT NULL CHECK (tipo IN ('MADRE', 'PADRE', 'TUTOR_LEGAL', 'OTRO')),
    principal boolean NOT NULL DEFAULT false,
    PRIMARY KEY (tenant_id, estudiante_id, representante_id),
    CHECK (estudiante_id <> representante_id),
    FOREIGN KEY (tenant_id, estudiante_id) REFERENCES perfil_estudiante (tenant_id, persona_id),
    FOREIGN KEY (tenant_id, representante_id) REFERENCES perfil_representante (tenant_id, persona_id)
);

CREATE INDEX idx_vinculo_representante ON vinculo_estudiante_representante (tenant_id, representante_id);
CREATE UNIQUE INDEX uq_vinculo_representante_principal
    ON vinculo_estudiante_representante (tenant_id, estudiante_id) WHERE principal;

DO $$
DECLARE nombre_tabla text;
BEGIN
  FOREACH nombre_tabla IN ARRAY ARRAY[
    'persona', 'perfil_estudiante', 'perfil_docente', 'perfil_representante',
    'vinculo_estudiante_representante'
  ] LOOP
    EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', nombre_tabla);
    EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', nombre_tabla);
    EXECUTE format(
      'CREATE POLICY tenant_aislamiento ON %I USING (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid) WITH CHECK (tenant_id = NULLIF(current_setting(''app.tenant_id'', true), '''')::uuid)',
      nombre_tabla);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON %I TO peo_app', nombre_tabla);
  END LOOP;
END $$;
