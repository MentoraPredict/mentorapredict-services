package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.out.ModuleOutboxPort;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The outbox of the module changes of the institution. A delivery locks the oldest pending event
 * and marks it published in the same transaction, so a failed delivery leaves it pending and a
 * second instance skips the one that the first is delivering.
 */
final class JdbcModuleOutbox implements ModuleOutboxPort {
  private final InstitutionJdbc db;

  JdbcModuleOutbox(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public boolean deliverNext(UUID institutionId, Consumer<ModuleSwitched> delivery) {
    return TenantScope.enTenant(
        institutionId, () -> db.run(institutionId, () -> deliver(institutionId, delivery)));
  }

  private Boolean deliver(UUID institutionId, Consumer<ModuleSwitched> delivery) {
    List<ModuleSwitched> pending =
        db.jdbc()
            .query(
                """
                select event_id, module_code, enabled, occurred_at
                from ten.module_outbox
                where tenant_id = ? and published_at is null
                order by occurred_at, event_id
                limit 1 for update skip locked
                """,
                (row, number) ->
                    new ModuleSwitched(
                        row.getObject("event_id", UUID.class),
                        row.getString("module_code"),
                        row.getBoolean("enabled"),
                        row.getTimestamp("occurred_at").toInstant()),
                institutionId);
    if (pending.isEmpty()) {
      return Boolean.FALSE;
    }
    ModuleSwitched event = pending.getFirst();
    delivery.accept(event);
    db.jdbc()
        .update(
            "update ten.module_outbox set published_at = CURRENT_TIMESTAMP"
                + " where tenant_id = ? and event_id = ?",
            institutionId,
            event.eventId());
    return Boolean.TRUE;
  }
}
