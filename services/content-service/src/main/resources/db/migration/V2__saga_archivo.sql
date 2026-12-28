-- CNT upload and antivirus review saga (MPC-436, T-S2-02).
--
-- Each row tracks the signed upload link and the analysis deadline of one content file. The
-- object key, bucket and bytes belong to file-service and S3: this schema only keeps opaque
-- identifiers, the declared hash and the allowed type and size.

CREATE TABLE cnt.saga_archivo (
    tenant_id             uuid        NOT NULL,
    id                    uuid        NOT NULL,
    contenido_id          uuid        NOT NULL,
    archivo_id            uuid        NOT NULL,
    estado                text        NOT NULL,
    version               bigint      NOT NULL DEFAULT 0,
    hash_sha256           text        NOT NULL,
    tipo_mime             text        NOT NULL,
    tamano_bytes          bigint      NOT NULL,
    intentos_analisis     integer     NOT NULL DEFAULT 0,
    creada_en             timestamptz NOT NULL,
    enlace_expira_en      timestamptz NOT NULL,
    enlace_usado_en       timestamptz,
    analisis_solicitado_en timestamptz,
    plazo_veredicto_en    timestamptz NOT NULL,
    resuelta_en           timestamptz,
    motivo_cierre         text,
    actualizado_en        timestamptz NOT NULL,
    CONSTRAINT pk_saga_archivo PRIMARY KEY (tenant_id, id),
    CONSTRAINT fk_saga_archivo_contenido FOREIGN KEY (tenant_id, contenido_id)
        REFERENCES cnt.contenido (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_saga_archivo_estado CHECK (
        estado IN ('ENLACE_EMITIDO', 'EN_ANALISIS', 'PUBLICADO', 'EN_CUARENTENA')
    ),
    CONSTRAINT ck_saga_archivo_version CHECK (version >= 0),
    CONSTRAINT ck_saga_archivo_hash CHECK (hash_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_saga_archivo_mime
        CHECK (btrim(tipo_mime) <> '' AND char_length(tipo_mime) <= 200),
    CONSTRAINT ck_saga_archivo_tamano CHECK (tamano_bytes > 0),
    CONSTRAINT ck_saga_archivo_intentos CHECK (intentos_analisis >= 0),
    CONSTRAINT ck_saga_archivo_plazos CHECK (
        enlace_expira_en >= creada_en AND plazo_veredicto_en >= creada_en
    ),
    CONSTRAINT ck_saga_archivo_uso CHECK (
        enlace_usado_en IS NULL
        OR (enlace_usado_en >= creada_en AND enlace_usado_en < enlace_expira_en)
    ),
    CONSTRAINT ck_saga_archivo_cierre CHECK (
        (estado IN ('ENLACE_EMITIDO', 'EN_ANALISIS')
            AND resuelta_en IS NULL AND motivo_cierre IS NULL)
        OR (estado = 'PUBLICADO'
            AND resuelta_en IS NOT NULL AND motivo_cierre IS NULL)
        OR (estado = 'EN_CUARENTENA'
            AND resuelta_en IS NOT NULL
            AND motivo_cierre IS NOT NULL
            AND btrim(motivo_cierre) <> ''
            AND char_length(motivo_cierre) <= 500)
    )
);

COMMENT ON TABLE cnt.saga_archivo IS
    'Signed upload and antivirus review saga of a content file; never stores bytes or object keys.';

-- Institutions with at least one saga. The reconciliation job reads this routing table without
-- RLS to enter every tenant before reading the protected saga table.
CREATE TABLE cnt.saga_archivo_tenant (
    tenant_id     uuid        PRIMARY KEY,
    registrado_en timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE cnt.saga_archivo_tenant IS
    'Tenants with upload sagas; used by the reconciliation job to iterate every institution.';

CREATE UNIQUE INDEX uq_saga_archivo_abierta
    ON cnt.saga_archivo (tenant_id, archivo_id)
    WHERE estado IN ('ENLACE_EMITIDO', 'EN_ANALISIS');
CREATE INDEX ix_saga_archivo_contenido ON cnt.saga_archivo (tenant_id, contenido_id);
CREATE INDEX ix_saga_archivo_plazo ON cnt.saga_archivo (tenant_id, plazo_veredicto_en)
    WHERE estado IN ('ENLACE_EMITIDO', 'EN_ANALISIS');
CREATE INDEX ix_saga_archivo_creada ON cnt.saga_archivo (tenant_id, creada_en);

ALTER TABLE cnt.saga_archivo ENABLE ROW LEVEL SECURITY;
ALTER TABLE cnt.saga_archivo FORCE ROW LEVEL SECURITY;
CREATE POLICY aislamiento_institucion ON cnt.saga_archivo
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

GRANT SELECT, INSERT, UPDATE, DELETE ON cnt.saga_archivo TO ${runtimeRole};
GRANT SELECT, INSERT, UPDATE, DELETE ON cnt.saga_archivo_tenant TO ${runtimeRole};
