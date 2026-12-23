package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.application.breach.BreachRegistry;
import ec.edu.mentora.aud.application.port.in.BreachUseCase.NewBreach;
import ec.edu.mentora.aud.application.port.out.BreachStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.Breach;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** Breaches are kept with what they reached, and every use of them leaves a trace. */
class BreachRegistryTest {
  private final UUID tenant = UUID.randomUUID();
  private final UUID caller = UUID.randomUUID();
  private final Store store = new Store();
  private final Fakes.Records records = new Fakes.Records();
  private final BreachRegistry registry =
      new BreachRegistry(store, records, UUID::randomUUID, Fakes.clock());

  private final NewBreach request =
      new NewBreach(
          Fakes.NOW.minusSeconds(60),
          "  A shared password was used  ",
          Fakes.NOW.minusSeconds(3600),
          Fakes.NOW,
          UUID.randomUUID(),
          "STUDENT");

  private BreachReport register() {
    return TenantScope.enTenant(tenant, () -> registry.register(caller, request));
  }

  @Test
  void aBreachIsStoredWithTheResourcesItsPeriodReached() {
    BreachReport report = register();

    Breach breach = report.breach();
    assertThat(breach.tenantId()).isEqualTo(tenant);
    assertThat(breach.registeredBy()).isEqualTo(caller);
    assertThat(breach.registeredAt()).isEqualTo(Fakes.NOW);
    assertThat(breach.summary()).isEqualTo("A shared password was used");
    assertThat(report.affected()).isEqualTo(store.reached);
    assertThat(store.added).containsExactly(breach);
    assertThat(store.askedFor)
        .containsExactly(request.from(), request.to(), request.actorId(), "STUDENT");
    assertThat(records.entries)
        .singleElement()
        .satisfies(entry -> assertThat(entry.purpose()).isEqualTo("BREACH_REGISTER"));
  }

  @Test
  void readingABreachReturnsWhatItAffected() {
    Breach breach = register().breach();

    Optional<BreachReport> found =
        TenantScope.enTenant(tenant, () -> registry.read(caller, breach.id()));

    assertThat(found).contains(new BreachReport(breach, store.reached));
    assertThat(records.entries)
        .extracting(AuditEntry::purpose)
        .containsExactly("BREACH_REGISTER", "BREACH_READ");
  }

  @Test
  void listingIsRecordedAndAnUnknownBreachIsEmpty() {
    Page<Breach> page = TenantScope.enTenant(tenant, () -> registry.list(caller, 20, null));
    Optional<BreachReport> missing =
        TenantScope.enTenant(tenant, () -> registry.read(caller, UUID.randomUUID()));

    assertThat(page.items()).isEmpty();
    assertThat(missing).isEmpty();
    assertThat(records.entries)
        .extracting(AuditEntry::purpose)
        .containsExactly("BREACH_QUERY", "BREACH_READ");
  }

  @SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
  private static final class Store implements BreachStore {
    final List<AffectedResource> reached =
        List.of(new AffectedResource("STUDENT", UUID.randomUUID()));
    final List<Breach> added = new ArrayList<>();
    final List<@Nullable Object> askedFor = new ArrayList<>();

    @Override
    public List<AffectedResource> reached(
        Instant from, Instant to, @Nullable UUID actorId, @Nullable String resourceType) {
      askedFor.add(from);
      askedFor.add(to);
      askedFor.add(actorId);
      askedFor.add(resourceType);
      return reached;
    }

    @Override
    public void add(Breach breach, List<AffectedResource> affected) {
      added.add(breach);
    }

    @Override
    public Page<Breach> list(int limit, @Nullable String cursor) {
      return new Page<>(List.copyOf(added), null);
    }

    @Override
    public Optional<Breach> find(UUID breachId) {
      return added.stream().filter(breach -> breach.id().equals(breachId)).findFirst();
    }

    @Override
    public List<AffectedResource> affectedBy(UUID breachId) {
      return reached;
    }
  }
}
