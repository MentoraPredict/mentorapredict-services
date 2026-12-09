package ec.edu.mentora.attendance.application.port.out;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OutboxEvent(
    UUID tenantId,
    UUID eventId,
    String aggregateType,
    UUID aggregateId,
    String eventType,
    Instant occurredAt,
    Map<String, Object> payload) {
  public OutboxEvent {
    payload = java.util.Collections.unmodifiableMap(new java.util.HashMap<>(payload));
  }

  @Override
  public Map<String, Object> payload() {
    return java.util.Collections.unmodifiableMap(new java.util.HashMap<>(payload));
  }
}
