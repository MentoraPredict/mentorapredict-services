package ec.edu.mentora.assignment.application.port.out;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** One event committed to the transactional outbox of ASG. */
public record OutboxEvent(
    UUID tenantId,
    UUID id,
    String agregadoTipo,
    UUID agregadoId,
    UUID claveParticion,
    String tipo,
    String topico,
    String correlationId,
    Instant ocurridoEn,
    Map<String, Object> datos) {

  public OutboxEvent {
    Objects.requireNonNull(tenantId, "tenantId");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(agregadoTipo, "agregadoTipo");
    Objects.requireNonNull(agregadoId, "agregadoId");
    Objects.requireNonNull(claveParticion, "claveParticion");
    Objects.requireNonNull(tipo, "tipo");
    Objects.requireNonNull(topico, "topico");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    Objects.requireNonNull(datos, "datos");
    if (agregadoTipo.isBlank() || tipo.isBlank() || topico.isBlank() || correlationId.isBlank()) {
      throw new IllegalArgumentException(
          "The aggregate, event type, topic and correlation id are required");
    }
    if (id.equals(tenantId)) {
      throw new IllegalArgumentException("The event id must differ from the tenant id");
    }
    datos = Collections.unmodifiableMap(new LinkedHashMap<>(datos));
  }
}
