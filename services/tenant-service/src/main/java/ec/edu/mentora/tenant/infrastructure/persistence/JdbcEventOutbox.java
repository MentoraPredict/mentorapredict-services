package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.platform.trace.TraceParent;
import ec.edu.mentora.tenant.application.port.out.EventOutboxPort;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The outbox of the events of the institution. A delivery locks the oldest pending event and marks
 * it published in the same transaction, so a failed delivery leaves it pending and a second
 * instance skips the one that the first is delivering.
 */
final class JdbcEventOutbox implements EventOutboxPort {
  private final InstitutionJdbc db;

  JdbcEventOutbox(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public boolean deliverNext(UUID institutionId, Consumer<TenantEvent> delivery) {
    return TenantScope.enTenant(
        institutionId, () -> db.run(institutionId, () -> deliver(institutionId, delivery)));
  }

  private Boolean deliver(UUID institutionId, Consumer<TenantEvent> delivery) {
    List<Pending> pending =
        db.jdbc()
            .query(
                """
                select event_id, event_type, module_code, enabled, payload::text as payload,
                       occurred_at, traceparent
                from ten.event_outbox
                where tenant_id = ? and published_at is null
                order by occurred_at, event_id
                limit 1 for update skip locked
                """,
                (row, number) -> new Pending(event(row), row.getString("traceparent")),
                institutionId);
    if (pending.isEmpty()) {
      return Boolean.FALSE;
    }
    TenantEvent event = pending.getFirst().event();
    TraceParent.continuing(pending.getFirst().traceParent(), () -> delivery.accept(event));
    db.jdbc()
        .update(
            "update ten.event_outbox set published_at = CURRENT_TIMESTAMP"
                + " where tenant_id = ? and event_id = ?",
            institutionId,
            event.eventId());
    return Boolean.TRUE;
  }

  private static TenantEvent event(ResultSet row) throws SQLException {
    UUID eventId = row.getObject("event_id", UUID.class);
    var occurredAt = row.getTimestamp("occurred_at").toInstant();
    if (RegistrationPayload.TYPE.equals(row.getString("event_type"))) {
      return RegistrationPayload.read(row.getString("payload")).toEvent(eventId, occurredAt);
    }
    if (ParameterPayload.TYPE.equals(row.getString("event_type"))) {
      return ParameterPayload.read(row.getString("payload")).toEvent(eventId, occurredAt);
    }
    return new ModuleSwitched(
        eventId, row.getString("module_code"), row.getBoolean("enabled"), occurredAt);
  }

  private record Pending(TenantEvent event, @Nullable String traceParent) {}
}
