package ec.edu.mentora.content.application.port.out;

import ec.edu.mentora.content.application.TopicosCnt;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** One event committed to the transactional outbox of CNT. */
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

  /** Builds a CNT content event on {@code mp.cnt.contenido.v1}. */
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
        TopicosCnt.CONTENIDO,
        correlationId,
        ocurridoEn,
        datos);
  }
}
