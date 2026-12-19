package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A module event that was waiting before V11 is delivered after it, as a module event. */
class OutboxMigrationIT {

  @Test
  void aModuleEventThatWasPendingBeforeTheMigrationIsStillDelivered() {
    UUID id = UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    try (TenantDatabase database = new TenantDatabase()) {
      database.startUpTo("10");
      InstitutionJdbc owner = database.owner();
      TenantContext.set(id);
      try {
        owner.run(
            id,
            () -> {
              owner.jdbc().update("insert into ten.installation (institution_id) values (?)", id);
              owner
                  .jdbc()
                  .update(
                      "insert into ten.institution (tenant_id, name, status)"
                          + " values (?, 'Colegio', 'ACTIVE')",
                      id);
              return owner
                  .jdbc()
                  .update(
                      "insert into ten.module_outbox"
                          + " (tenant_id, event_id, module_code, enabled, occurred_at)"
                          + " values (?, ?, 'MOD-05', true, '2026-12-11T10:00:00Z')",
                      id,
                      eventId);
            });
      } finally {
        TenantContext.clear();
      }

      database.migrate();

      List<TenantEvent> events = new ArrayList<>();
      new JdbcEventOutbox(database.application()).deliverNext(id, events::add);
      assertThat(events)
          .containsExactly(
              new ModuleSwitched(eventId, "MOD-05", true, Instant.parse("2026-12-11T10:00:00Z")));
    }
  }
}
