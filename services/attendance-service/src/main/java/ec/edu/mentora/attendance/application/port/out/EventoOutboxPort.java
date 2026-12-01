package ec.edu.mentora.attendance.application.port.out;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface EventoOutboxPort {

  void guardar(
      UUID tenantId,
      UUID eventId,
      String aggregateType,
      UUID aggregateId,
      String eventType,
      Instant occurredAt,
      Map<String, Object> data);
}
