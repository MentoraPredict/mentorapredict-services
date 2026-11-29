-- Local Module C fixture schema. It is not a service schema: it gives the classroom and
-- attendance work one institution, three classrooms, forty students and one teacher to start
-- from. Each service adds its own tables and migrations when it is implemented.
--
-- Every table carries tenant_id and row-level security, following rule H7 (DOC-ARQ-06 section 5).
-- The seed runs as svc_migrator and sets app.tenant_id before inserting; the services run as
-- svc_app and set it in each transaction.

CREATE TABLE IF NOT EXISTS institucion (
    tenant_id  uuid        PRIMARY KEY,
    amie       text        NOT NULL UNIQUE,
    nombre     text        NOT NULL CHECK (btrim(nombre) <> ''),
    plan       text        NOT NULL,
    creada_en  timestamptz NOT NULL
);

CREATE TABLE IF NOT EXISTS docente (
    tenant_id  uuid NOT NULL REFERENCES institucion (tenant_id),
    id         uuid NOT NULL,
    nombres    text NOT NULL CHECK (btrim(nombres) <> ''),
    apellidos  text NOT NULL CHECK (btrim(apellidos) <> ''),
    correo     text NOT NULL,
    PRIMARY KEY (tenant_id, id),
    UNIQUE (tenant_id, correo)
);

CREATE TABLE IF NOT EXISTS aula (
    tenant_id   uuid NOT NULL REFERENCES institucion (tenant_id),
    id          uuid NOT NULL,
    nombre      text NOT NULL CHECK (btrim(nombre) <> ''),
    codigo      text NOT NULL,
    periodo     text NOT NULL,
    docente_id  uuid NOT NULL,
    PRIMARY KEY (tenant_id, id),
    UNIQUE (tenant_id, codigo),
    FOREIGN KEY (tenant_id, docente_id) REFERENCES docente (tenant_id, id)
);

CREATE TABLE IF NOT EXISTS estudiante (
    tenant_id  uuid NOT NULL REFERENCES institucion (tenant_id),
    id         uuid NOT NULL,
    nombres    text NOT NULL CHECK (btrim(nombres) <> ''),
    apellidos  text NOT NULL CHECK (btrim(apellidos) <> ''),
    correo     text NOT NULL,
    PRIMARY KEY (tenant_id, id),
    UNIQUE (tenant_id, correo)
);

CREATE TABLE IF NOT EXISTS matricula (
    tenant_id       uuid NOT NULL,
    aula_id         uuid NOT NULL,
    estudiante_id   uuid NOT NULL,
    matriculado_en  timestamptz NOT NULL,
    PRIMARY KEY (tenant_id, aula_id, estudiante_id),
    FOREIGN KEY (tenant_id, aula_id) REFERENCES aula (tenant_id, id),
    FOREIGN KEY (tenant_id, estudiante_id) REFERENCES estudiante (tenant_id, id)
);

ALTER TABLE institucion ENABLE ROW LEVEL SECURITY;
ALTER TABLE institucion FORCE ROW LEVEL SECURITY;
ALTER TABLE docente ENABLE ROW LEVEL SECURITY;
ALTER TABLE docente FORCE ROW LEVEL SECURITY;
ALTER TABLE aula ENABLE ROW LEVEL SECURITY;
ALTER TABLE aula FORCE ROW LEVEL SECURITY;
ALTER TABLE estudiante ENABLE ROW LEVEL SECURITY;
ALTER TABLE estudiante FORCE ROW LEVEL SECURITY;
ALTER TABLE matricula ENABLE ROW LEVEL SECURITY;
ALTER TABLE matricula FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS aislamiento_tenant ON institucion;
CREATE POLICY aislamiento_tenant ON institucion
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

DROP POLICY IF EXISTS aislamiento_tenant ON docente;
CREATE POLICY aislamiento_tenant ON docente
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

DROP POLICY IF EXISTS aislamiento_tenant ON aula;
CREATE POLICY aislamiento_tenant ON aula
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

DROP POLICY IF EXISTS aislamiento_tenant ON estudiante;
CREATE POLICY aislamiento_tenant ON estudiante
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

DROP POLICY IF EXISTS aislamiento_tenant ON matricula;
CREATE POLICY aislamiento_tenant ON matricula
    USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE, DELETE
    ON institucion, docente, aula, estudiante, matricula
    TO svc_app;
