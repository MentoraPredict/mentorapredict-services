package ec.edu.mentora.attendance.infrastructure.audit;

import ec.edu.mentora.attendance.application.port.out.AuditPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Repository
class AuditJooqAdapter implements AuditPort {
  private final DSLContext sql;
  private final ObjectMapper mapper;

  AuditJooqAdapter(DSLContext sql, ObjectMapper mapper) {
    this.sql = sql;
    this.mapper = mapper;
  }

  @Override
  public void record(AuditEntry entry) {
    UUID tenantId = TenantContext.require();
    if (!tenantId.equals(entry.tenantId())) {
      throw new IllegalArgumentException("The audit entry belongs to another institution");
    }
    try {
      TenantSql.enTenant(sql, tenantId)
          .execute(
              """
          insert into justification_audit
            (tenant_id, id, justification_id, actor_id, action, occurred_at, details)
          values (?, ?, ?, ?, ?, cast(? as timestamptz), cast(? as jsonb))
          """,
              tenantId,
              UUID.randomUUID(),
              entry.justificationId(),
              entry.actorId(),
              entry.action(),
              entry.occurredAt(),
              mapper.writeValueAsString(entry.details()));
    } catch (JacksonException exception) {
      throw new IllegalStateException("Could not serialize the audit event", exception);
    }
  }
}
