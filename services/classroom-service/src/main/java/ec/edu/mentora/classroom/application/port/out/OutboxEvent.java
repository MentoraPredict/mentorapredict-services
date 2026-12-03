package ec.edu.mentora.classroom.application.port.out;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One event committed to the transactional outbox.
 *
 * <p>The event identifier stays stable across publications, so a consumer can deduplicate a
 * redelivery. The payload is a small JSON object with identifiers and timestamps only.
 */
public record OutboxEvent(
    UUID tenantId,
    UUID id,
    String agregadoTipo,
    UUID agregadoId,
    String tipo,
    String correlationId,
    Instant ocurridoEn,
    Map<String, Object> datos) {

  public OutboxEvent {
    Objects.requireNonNull(tenantId, "tenantId");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(agregadoTipo, "agregadoTipo");
    Objects.requireNonNull(agregadoId, "agregadoId");
    Objects.requireNonNull(tipo, "tipo");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    Objects.requireNonNull(datos, "datos");
    if (agregadoTipo.isBlank() || tipo.isBlank() || correlationId.isBlank()) {
      throw new IllegalArgumentException(
          "The aggregate, event type and correlation cannot be blank");
    }
    datos = Collections.unmodifiableMap(new LinkedHashMap<>(datos));
  }
}
