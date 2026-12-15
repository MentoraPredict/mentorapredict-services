package ec.edu.mentora.peo;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.evento.ValidacionEventoPeo;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Test-only consumer with an atomic inbox and a minimal simulated effect. */
final class ConsumidorSimuladoPeo {
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaccion;
  private final ObjectMapper json;

  ConsumidorSimuladoPeo(JdbcTemplate jdbc, TransactionTemplate transaccion, ObjectMapper json) {
    this.jdbc = jdbc;
    this.transaccion = transaccion;
    this.json = json;
  }

  EventoPeo deserializar(String mensaje) {
    EventoPeo evento = json.readValue(mensaje, EventoPeo.class);
    ValidacionEventoPeo.validar(evento);
    return evento;
  }

  boolean procesar(String mensaje, boolean fallar) {
    EventoPeo evento = deserializar(mensaje);
    return Boolean.TRUE.equals(
        transaccion.execute(
            estado -> {
              int insertados =
                  jdbc.update(
                      "insert into peo_test_inbox (tenant_id, event_id) values (?, ?) "
                          + "on conflict do nothing",
                      evento.tenantId(),
                      evento.id());
              if (insertados == 0) {
                return false;
              }
              jdbc.update(
                  "insert into peo_test_efecto (tenant_id, event_id, tipo) values (?, ?, ?)",
                  evento.tenantId(),
                  evento.id(),
                  evento.tipo());
              if (fallar) {
                throw new IllegalStateException("fallo simulado");
              }
              return true;
            }));
  }

  int contar(String tabla, UUID tenant) {
    String consulta =
        switch (tabla) {
          case "inbox" -> "select count(*) from peo_test_inbox where tenant_id = ?";
          case "efecto" -> "select count(*) from peo_test_efecto where tenant_id = ?";
          default -> throw new IllegalArgumentException("Tabla de prueba desconocida");
        };
    return Objects.requireNonNull(jdbc.queryForObject(consulta, Integer.class, tenant));
  }
}
