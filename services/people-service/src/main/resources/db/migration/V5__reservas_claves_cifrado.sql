-- Provisioning and recovery are administrative operations; the runtime may only reserve uses.
CREATE TABLE peo_clave_uso (
    clave_id varchar(64) NOT NULL,
    version integer NOT NULL CHECK (version > 0),
    epoca uuid NOT NULL,
    usos bigint NOT NULL CHECK (usos >= 0 AND usos <= 1000000),
    limite bigint NOT NULL CHECK (limite BETWEEN 1 AND 1000000 AND usos <= limite),
    habilitada boolean NOT NULL DEFAULT false,
    PRIMARY KEY (clave_id, version)
);
REVOKE ALL ON peo_clave_uso FROM PUBLIC, peo_app;

CREATE FUNCTION peo_reservar_uso_clave(p_id text, p_version integer, p_epoca uuid, p_limite bigint)
RETURNS boolean LANGUAGE sql SECURITY DEFINER SET search_path = pg_catalog AS $$
    WITH reserva AS (
        UPDATE public.peo_clave_uso SET usos = usos + 1
        WHERE clave_id = p_id AND version = p_version AND epoca = p_epoca
          AND habilitada AND limite = p_limite AND usos < limite
        RETURNING 1
    ) SELECT EXISTS (SELECT 1 FROM reserva)
$$;
REVOKE ALL ON FUNCTION peo_reservar_uso_clave(text, integer, uuid, bigint) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION peo_reservar_uso_clave(text, integer, uuid, bigint) TO peo_app;
