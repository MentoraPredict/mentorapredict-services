ALTER TABLE outbox_evento ENABLE ROW LEVEL SECURITY;
ALTER TABLE outbox_evento FORCE ROW LEVEL SECURITY;

CREATE POLICY outbox_tenant_isolation ON outbox_evento
    USING (
        tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
        OR current_user = 'peo_migrator'
    )
    WITH CHECK (
        tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
        OR current_user = 'peo_migrator'
    );

REVOKE ALL ON outbox_evento FROM peo_app;
GRANT INSERT ON outbox_evento TO peo_app;

CREATE FUNCTION peo_outbox_pendientes(limite integer)
RETURNS TABLE (id uuid, tenant_id uuid, topic varchar, payload text)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
    SELECT evento.id, evento.tenant_id, evento.topic, evento.payload::text
    FROM outbox_evento AS evento
    WHERE evento.published_at IS NULL
    ORDER BY evento.occurred_at, evento.id
    LIMIT GREATEST(1, LEAST(limite, 1000))
$$;

CREATE FUNCTION peo_outbox_marcar_publicado(evento_id uuid)
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
    WITH marcado AS (
        UPDATE outbox_evento
        SET published_at = current_timestamp, attempts = attempts + 1
        WHERE id = evento_id AND published_at IS NULL
        RETURNING 1
    )
    SELECT count(*)::integer FROM marcado
$$;

CREATE FUNCTION peo_outbox_registrar_fallo(evento_id uuid)
RETURNS integer
LANGUAGE sql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
    WITH actualizado AS (
        UPDATE outbox_evento
        SET attempts = attempts + 1
        WHERE id = evento_id AND published_at IS NULL
        RETURNING 1
    )
    SELECT count(*)::integer FROM actualizado
$$;

REVOKE ALL ON FUNCTION peo_outbox_pendientes(integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION peo_outbox_marcar_publicado(uuid) FROM PUBLIC;
REVOKE ALL ON FUNCTION peo_outbox_registrar_fallo(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION peo_outbox_pendientes(integer) TO peo_app;
GRANT EXECUTE ON FUNCTION peo_outbox_marcar_publicado(uuid) TO peo_app;
GRANT EXECUTE ON FUNCTION peo_outbox_registrar_fallo(uuid) TO peo_app;
