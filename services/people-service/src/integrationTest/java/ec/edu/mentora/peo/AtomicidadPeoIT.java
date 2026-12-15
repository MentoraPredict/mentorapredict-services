package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.infrastructure.outbox.OutboxEventoPeoAdapter;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@PruebaDeIntegracion
class AtomicidadPeoIT extends AtomicidadPeoConsultas {
  @Autowired private RegistrarPersonaUseCase personas;
  @Autowired private PersonaCommandsPort comandos;
  @Autowired private OutboxEventoPeoAdapter outbox;
  private final UUID tenant = UUID.randomUUID();

  @AfterEach
  void clearTenant() {
    TenantContext.clear();
  }

  @Test
  void commitCreatesBusinessAndEventForCorrectTenant() {
    TenantContext.set(tenant);
    UUID id = personas.crear(new byte[] {1}).id();
    assertThat(personExists(tenant, id)).isTrue();
    assertThat(personExists(UUID.randomUUID(), id)).isFalse();
    assertThat(eventsFor(tenant)).isEqualTo(1);
    assertThat(eventsFor(UUID.randomUUID())).isZero();
  }

  @Test
  void exceptionAfterBothWritesRollsBackBoth() {
    TenantContext.set(tenant);
    assertThatThrownBy(
            () ->
                transaction()
                    .executeWithoutResult(
                        status -> {
                          personas.crear(new byte[] {1});
                          throw new IllegalStateException("synthetic rollback");
                        }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("synthetic rollback");
    assertThat(personCount(tenant)).isZero();
    assertThat(eventsFor(tenant)).isZero();
  }

  @Test
  void failedOutboxInsertRollsBackBusinessWrite() {
    TenantContext.set(tenant);
    UUID eventId = UUID.randomUUID();
    var event = EventoOutboxPrueba.crear(eventId, tenant);
    transaction().executeWithoutResult(status -> outbox.registrar(event));
    UUID person = UUID.randomUUID();
    assertThatThrownBy(
            () ->
                transaction()
                    .executeWithoutResult(
                        status -> {
                          comandos.crear(EventoOutboxPrueba.persona(person));
                          outbox.registrar(event);
                        }))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThat(personExists(tenant, person)).isFalse();
    assertThat(eventsFor(tenant)).isEqualTo(1);
  }

  private long eventsFor(UUID selectedTenant) {
    return java.util.Arrays.stream(outbox.pendientes(100))
        .filter(event -> event.tenantId().equals(selectedTenant))
        .count();
  }
}
