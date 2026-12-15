package ec.edu.mentora.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import ec.edu.mentora.tenant.application.institution.PublishEvents;
import ec.edu.mentora.tenant.application.port.out.EventOutboxPort;
import ec.edu.mentora.tenant.application.port.out.EventPublisherPort;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.ModuleSwitched;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class PublishEventsTest {
  private final UUID id = UUID.randomUUID();
  private final PendingEvents outbox = new PendingEvents();
  private final SentEvents sent = new SentEvents();
  private final PublishEvents publish = new PublishEvents(() -> id, outbox, sent);

  private static ModuleSwitched event(String code, boolean enabled) {
    return new ModuleSwitched(
        UUID.randomUUID(), code, enabled, Instant.parse("2026-12-11T10:00:00Z"));
  }

  @Test
  void publishesThePendingEventsOldestFirst() {
    ModuleSwitched first = event("MOD-05", false);
    ModuleSwitched second = event("MOD-05", true);
    outbox.add(first);
    outbox.add(second);

    assertThat(publish.publishPending()).isEqualTo(2);

    assertThat(sent.events).containsExactly(first, second);
    assertThat(outbox.pending).isEmpty();
  }

  @Test
  void aRegistrationAndTheModuleChangesShareTheOrderOfTheOutbox() {
    InstitutionRegistered registered =
        new InstitutionRegistered(
            UUID.randomUUID(),
            "17H00001",
            "Colegio",
            List.of("MOD-01"),
            LocalDate.of(2026, 12, 11),
            Instant.parse("2026-12-11T09:00:00Z"));
    ModuleSwitched module = event("MOD-05", true);
    outbox.add(registered);
    outbox.add(module);

    assertThat(publish.publishPending()).isEqualTo(2);

    assertThat(sent.events).containsExactly(registered, module);
  }

  @Test
  void withNothingPendingPublishesNothing() {
    assertThat(publish.publishPending()).isZero();
    assertThat(sent.events).isEmpty();
  }

  @Test
  void anEventThatCannotBeSentStaysPendingAndStopsTheOnesAfterIt() {
    ModuleSwitched first = event("MOD-05", false);
    ModuleSwitched second = event("MOD-06", false);
    outbox.add(first);
    outbox.add(second);
    sent.failing = true;

    assertThatThrownBy(publish::publishPending).isInstanceOf(ServiceUnavailableException.class);

    assertThat(outbox.pending).containsExactly(first, second);
    sent.failing = false;
    assertThat(publish.publishPending()).isEqualTo(2);
    assertThat(sent.events).containsExactly(first, second);
  }

  @Test
  void whileTheInstitutionIsNotInstalledNothingIsPublished() {
    PublishEvents notInstalled =
        new PublishEvents(
            () -> {
              throw new ServiceUnavailableException("not installed");
            },
            outbox,
            sent);
    outbox.add(event("MOD-05", false));

    assertThatThrownBy(notInstalled::publishPending)
        .isInstanceOf(ServiceUnavailableException.class);
    assertThat(outbox.pending).hasSize(1);
  }

  /** Delivers like the database: an event leaves the queue only if its delivery returns. */
  private static final class PendingEvents implements EventOutboxPort {
    private final Deque<TenantEvent> pending = new ArrayDeque<>();

    void add(TenantEvent event) {
      pending.add(event);
    }

    @Override
    public boolean deliverNext(UUID institutionId, Consumer<TenantEvent> delivery) {
      TenantEvent next = pending.peekFirst();
      if (next == null) {
        return false;
      }
      delivery.accept(next);
      pending.removeFirst();
      return true;
    }
  }

  private static final class SentEvents implements EventPublisherPort {
    private final List<TenantEvent> events = new ArrayList<>();
    private boolean failing;

    @Override
    public void publish(UUID institutionId, TenantEvent event) {
      if (failing) {
        throw new ServiceUnavailableException("broker down");
      }
      events.add(event);
    }
  }
}
