package ec.edu.mentora.peo.application.evento;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record EventoPeo(
    UUID id,
    UUID tenantId,
    String correlationId,
    String tipo,
    String agregadoId,
    int schemaVersion,
    Instant occurredAt,
    Map<String, Object> data) {
  public EventoPeo {
    data = Map.copyOf(data);
  }
}
