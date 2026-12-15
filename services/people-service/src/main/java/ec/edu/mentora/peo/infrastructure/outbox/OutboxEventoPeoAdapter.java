package ec.edu.mentora.peo.infrastructure.outbox;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.evento.ValidacionEventoPeo;
import ec.edu.mentora.peo.application.port.out.OutboxEventPort;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

@Repository
public class OutboxEventoPeoAdapter implements OutboxEventPort {
  private final JdbcTemplate jdbc;
  private final ObjectWriter json;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "Spring manages the shared JdbcTemplate; retaining it preserves the configured transactional database access.")
  public OutboxEventoPeoAdapter(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json.writer();
  }

  @Override
  public void registrar(EventoPeo evento) {
    ValidacionEventoPeo.validar(evento);
    String payload;
    try {
      payload = json.writeValueAsString(evento);
    } catch (RuntimeException error) {
      throw new IllegalStateException("No se pudo codificar el evento PEO", error);
    }
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, evento.tenantId().toString());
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
            "select * from peo_outbox_pendientes(?)",
            (rs, row) ->
                new EventoPendiente(
                    rs.getObject("id", UUID.class),
                    rs.getObject("tenant_id", UUID.class),
                    rs.getString("topic"),
                    rs.getString("payload")),
            limite)
        .toArray(EventoPendiente[]::new);
  }

  public Optional<EventoPendiente> reservar(UUID reserva, int segundos) {
    return jdbc
        .query(
            "select * from peo_outbox_reservar(?, ?)",
            (rs, row) ->
                new EventoPendiente(
                    rs.getObject("id", UUID.class),
                    rs.getObject("tenant_id", UUID.class),
                    rs.getString("topic"),
                    rs.getString("payload")),
            reserva,
            segundos)
        .stream()
        .findFirst();
  }

  public boolean confirmarReserva(UUID id, UUID reserva) {
    return Integer.valueOf(1)
        .equals(
            jdbc.queryForObject(
                "select peo_outbox_confirmar_reserva(?, ?)", Integer.class, id, reserva));
  }

  public boolean fallarReserva(UUID id, UUID reserva) {
    return Integer.valueOf(1)
        .equals(
            jdbc.queryForObject(
                "select peo_outbox_fallar_reserva(?, ?)", Integer.class, id, reserva));
  }

  public void marcarPublicado(UUID id) {
    int actualizados =
        java.util.Objects.requireNonNull(
            jdbc.queryForObject("select peo_outbox_marcar_publicado(?)", Integer.class, id));
    if (actualizados > 1) {
      throw new IllegalStateException("El relay modificó más de un evento");
    }
  }

  public void registrarFallo(UUID id) {
    int actualizados =
        java.util.Objects.requireNonNull(
            jdbc.queryForObject("select peo_outbox_registrar_fallo(?)", Integer.class, id));
    if (actualizados > 1) {
      throw new IllegalStateException("El relay modificó más de un evento");
    }
  }

  public record EventoPendiente(UUID id, UUID tenantId, String topic, String payload) {}
}
