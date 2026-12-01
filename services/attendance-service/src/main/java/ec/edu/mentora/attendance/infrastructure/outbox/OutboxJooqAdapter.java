package ec.edu.mentora.attendance.infrastructure.outbox;

import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Repository
class OutboxJooqAdapter implements EventoOutboxPort {
  private final DSLContext sql;
  private final ObjectMapper mapper;

  OutboxJooqAdapter(DSLContext sql, ObjectMapper mapper) {
    this.sql = sql;
    this.mapper = mapper;
  }

  @Override
  public void guardar(OutboxEvent event) {
    try {
      sql.execute(
          """
          insert into outbox
            (tenant_id, id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
          values (?, ?, ?, ?, ?, cast(? as jsonb), ?)
          """,
          event.tenantId(),
          event.eventId(),
          event.aggregateType(),
          event.aggregateId(),
          event.eventType(),
          mapper.writeValueAsString(event.payload()),
          event.occurredAt());
    } catch (JacksonException exception) {
      throw new IllegalStateException("Could not serialize the outbox event", exception);
    }
  }
}
