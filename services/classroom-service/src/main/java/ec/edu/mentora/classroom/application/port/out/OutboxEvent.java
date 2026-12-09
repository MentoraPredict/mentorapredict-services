package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.TopicosAul;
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
 * redelivery. The payload is a small JSON object with identifiers and timestamps only. Each event
 * names its topic: the relay routes every aggregate to the topic declared for it.
 */
public record OutboxEvent(
    UUID tenantId,
    UUID id,
    String agregadoTipo,
    UUID agregadoId,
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
    Objects.requireNonNull(tipo, "tipo");
    Objects.requireNonNull(topico, "topico");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(ocurridoEn, "ocurridoEn");
    Objects.requireNonNull(datos, "datos");
    if (agregadoTipo.isBlank() || tipo.isBlank() || topico.isBlank() || correlationId.isBlank()) {
      throw new IllegalArgumentException(
          "The aggregate, event type, topic and correlation cannot be blank");
    }
    datos = Collections.unmodifiableMap(new LinkedHashMap<>(datos));
  }

  /** Builds a classroom event on the original classroom topic. */
  @SuppressWarnings("checkstyle:ParameterNumber")
  public OutboxEvent(
      UUID tenantId,
      UUID id,
      String agregadoTipo,
      UUID agregadoId,
      String tipo,
      String correlationId,
      Instant ocurridoEn,
      Map<String, Object> datos) {
    this(
        tenantId,
        id,
        agregadoTipo,
        agregadoId,
        tipo,
        TopicosAul.AULA,
        correlationId,
        ocurridoEn,
        datos);
  }
}
