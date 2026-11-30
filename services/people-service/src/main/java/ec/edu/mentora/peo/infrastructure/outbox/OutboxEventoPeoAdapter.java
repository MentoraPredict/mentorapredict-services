package ec.edu.mentora.peo.infrastructure.outbox;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.port.out.OutboxEventPort;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class OutboxEventoPeoAdapter implements OutboxEventPort {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public OutboxEventoPeoAdapter(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  @Override
  public void registrar(EventoPeo evento) {
    String payload;
    try {
      payload = json.writeValueAsString(evento);
    } catch (RuntimeException error) {
      throw new IllegalStateException("No se pudo codificar el evento PEO", error);
    }
    jdbc.update(
        "insert into outbox_evento (id, tenant_id, topic, payload, occurred_at) values (?, ?, ?, ?::jsonb, ?)",
        evento.id(),
        evento.tenantId(),
        ec.edu.mentora.peo.application.evento.EventosPeo.TOPIC,
        payload,
        java.sql.Timestamp.from(evento.occurredAt()));
  }

  public EventoPendiente[] pendientes(int limite) {
    return jdbc.query(
            "select id, tenant_id, topic, payload::text from outbox_evento where published_at is null order by occurred_at limit ?",
            (rs, row) ->
                new EventoPendiente(
                    rs.getObject("id", UUID.class),
                    rs.getObject("tenant_id", UUID.class),
                    rs.getString("topic"),
                    rs.getString("payload")),
            limite)
        .toArray(EventoPendiente[]::new);
  }

  public void marcarPublicado(UUID id) {
    jdbc.update(
        "update outbox_evento set published_at = current_timestamp, attempts = attempts + 1 where id = ? and published_at is null",
        id);
  }

  public void registrarFallo(UUID id) {
    jdbc.update("update outbox_evento set attempts = attempts + 1 where id = ?", id);
  }

  public record EventoPendiente(UUID id, UUID tenantId, String topic, String payload) {}
}
