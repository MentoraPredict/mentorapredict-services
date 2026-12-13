ALTER TABLE periodo_academico
    ADD COLUMN version bigint NOT NULL DEFAULT 0 CHECK (version >= 0);
