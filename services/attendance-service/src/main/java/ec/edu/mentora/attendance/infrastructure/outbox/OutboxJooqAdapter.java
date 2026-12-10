package ec.edu.mentora.attendance.infrastructure.outbox;

import ec.edu.mentora.attendance.application.port.out.EventoOutboxPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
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
    UUID tenantId = TenantContext.require();
    if (!tenantId.equals(event.tenantId())) {
      throw new IllegalArgumentException("The outbox event belongs to another institution");
    }
    try {
      TenantSql.enTenant(sql, tenantId)
          .execute(
              """
          insert into outbox_tenant (tenant_id) values (?)
          on conflict (tenant_id) do nothing
          """,
              tenantId);
      TenantSql.enTenant(sql, tenantId)
          .execute(
              """
          insert into outbox
            (tenant_id, id, aggregate_type, aggregate_id, event_type, payload, occurred_at)
          values (?, ?, ?, ?, ?, cast(? as jsonb), cast(? as timestamptz))
          """,
              tenantId,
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
