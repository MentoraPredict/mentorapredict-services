ALTER TABLE outbox_evento
    ADD COLUMN reserva_id uuid,
    ADD COLUMN reserva_hasta timestamptz,
    ADD COLUMN reintentar_desde timestamptz NOT NULL DEFAULT '-infinity';

CREATE FUNCTION peo_outbox_reservar(reserva uuid, segundos integer)
RETURNS TABLE (id uuid, tenant_id uuid, topic varchar, payload text)
LANGUAGE sql SECURITY DEFINER SET search_path = public, pg_temp AS $$
    WITH seleccionado AS (
        SELECT evento.id FROM outbox_evento evento
        WHERE evento.published_at IS NULL
          AND evento.reintentar_desde <= clock_timestamp()
          AND (evento.reserva_hasta IS NULL OR evento.reserva_hasta <= clock_timestamp())
        ORDER BY evento.occurred_at, evento.id
        FOR UPDATE SKIP LOCKED LIMIT 1
    )
    UPDATE outbox_evento evento
    SET reserva_id = reserva,
        reserva_hasta = clock_timestamp() + make_interval(secs => GREATEST(1, LEAST(segundos, 120)))
    FROM seleccionado WHERE evento.id = seleccionado.id
    RETURNING evento.id, evento.tenant_id, evento.topic, evento.payload::text
$$;

CREATE FUNCTION peo_outbox_confirmar_reserva(evento_id uuid, reserva uuid)
RETURNS integer LANGUAGE sql SECURITY DEFINER SET search_path = public, pg_temp AS $$
    WITH actualizado AS (
        UPDATE outbox_evento SET published_at = clock_timestamp(), attempts = attempts + 1,
            reserva_id = NULL, reserva_hasta = NULL
        WHERE id = evento_id AND reserva_id = reserva AND published_at IS NULL RETURNING 1
    ) SELECT count(*)::integer FROM actualizado
$$;

CREATE FUNCTION peo_outbox_fallar_reserva(evento_id uuid, reserva uuid)
RETURNS integer LANGUAGE sql SECURITY DEFINER SET search_path = public, pg_temp AS $$
    WITH actualizado AS (
        UPDATE outbox_evento SET attempts = attempts + 1, reserva_id = NULL, reserva_hasta = NULL,
            reintentar_desde = clock_timestamp() + interval '30 seconds'
        WHERE id = evento_id AND reserva_id = reserva AND published_at IS NULL RETURNING 1
    ) SELECT count(*)::integer FROM actualizado
$$;

REVOKE ALL ON FUNCTION peo_outbox_reservar(uuid, integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION peo_outbox_confirmar_reserva(uuid, uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION peo_outbox_fallar_reserva(uuid, uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION peo_outbox_reservar(uuid, integer) TO peo_app;
GRANT EXECUTE ON FUNCTION peo_outbox_confirmar_reserva(uuid, uuid) TO peo_app;
GRANT EXECUTE ON FUNCTION peo_outbox_fallar_reserva(uuid, uuid) TO peo_app;
