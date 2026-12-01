package ec.edu.mentora.attendance.infrastructure.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxJooqAdapter implements EventoOutboxPort {

  private final DSLContext sql;
  private final ObjectMapper objectMapper;

  public OutboxJooqAdapter(DSLContext sql, ObjectMapper objectMapper) {
    this.sql = sql;
    this.objectMapper = objectMapper;
  }

  @Override
  public void guardar(
      UUID tenantId,
      UUID eventId,
      String aggregateType,
      UUID aggregateId,
      String eventType,
      Instant occurredAt,
      Map<String, Object> data) {
    Map<String, Object> envelope = new LinkedHashMap<>();
    envelope.put("eventId", eventId);
    envelope.put("eventType", eventType);
    envelope.put("tenantId", tenantId);
    envelope.put("aggregateType", aggregateType);
    envelope.put("aggregateId", aggregateId);
    envelope.put("occurredAt", occurredAt);
    envelope.put("data", data);
    try {
      sql.execute(
          """
          insert into outbox
            (tenant_id, id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
          values (?, ?, ?, ?, ?, cast(? as jsonb), ?)
          """,
          tenantId,
          eventId,
          aggregateType,
          aggregateId,
          eventType,
          objectMapper.writeValueAsString(envelope),
          occurredAt);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Could not serialize the attendance event", exception);
    }
  }
}
