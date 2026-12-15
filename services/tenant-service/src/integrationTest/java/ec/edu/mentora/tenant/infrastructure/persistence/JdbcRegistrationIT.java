package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.domain.institution.Area;
import ec.edu.mentora.tenant.domain.institution.CorrectionVerdict;
import ec.edu.mentora.tenant.domain.institution.Funding;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Classification;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Correction;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile.Location;
import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.Regime;
import ec.edu.mentora.tenant.domain.institution.TenantEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The registration of the institution against a real PostgreSQL. */
class JdbcRegistrationIT {
  private static final TenantDatabase DATABASE = new TenantDatabase();
  private static final UUID ID = UUID.randomUUID();
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static JdbcInstitutionStore store;
  private static JdbcEventOutbox outbox;

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
    store = new JdbcInstitutionStore(DATABASE.application());
    outbox = new JdbcEventOutbox(DATABASE.application());
    store.install(
        new Institution(ID, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  private static CorrectionVerdict correct(Correction correction, Instant at) {
    Institution current = store.find(ID).orElseThrow();
    InstitutionProfile next = current.profile().correctedWith(correction);
    return store.correct(current.withProfile(next), current.profile().changesTo(next), null, at);
  }

  private static List<TenantEvent> pending() {
    List<TenantEvent> events = new ArrayList<>();
    while (outbox.deliverNext(ID, events::add)) {
      // Every delivery marks the event as published, so the loop ends when none is left.
    }
    return events;
  }

  @Test
  void theCorrectionThatCompletesTheDataRegistersOnceAndLeavesOneEventInTheOutbox() {
    Correction partial =
        new Correction(
            null,
            "17H00001",
            new Classification(null, Regime.SIERRA_AMAZONIA),
            new Location(null, null));
    Correction rest =
        new Correction(
            null,
            null,
            new Classification(Funding.FISCAL, null),
            new Location("D17D01", Area.URBANA));

    assertThat(correct(partial, AT)).isEqualTo(CorrectionVerdict.SAVED);
    assertThat(store.find(ID).orElseThrow().registeredAt()).isNull();
    assertThat(pending()).isEmpty();

    assertThat(correct(rest, AT.plusSeconds(60))).isEqualTo(CorrectionVerdict.SAVED_AND_REGISTERED);

    Institution registered = store.find(ID).orElseThrow();
    assertThat(registered.registeredAt()).isEqualTo(AT.plusSeconds(60));
    List<TenantEvent> events = pending();
    assertThat(events).hasSize(1);
    InstitutionRegistered event = (InstitutionRegistered) events.getFirst();
    assertThat(event.amie()).isEqualTo("17H00001");
    assertThat(event.name()).isEqualTo("Colegio");
    assertThat(event.startDate()).isEqualTo(LocalDate.of(2026, 12, 11));
    assertThat(event.occurredAt()).isEqualTo(AT.plusSeconds(60));
    assertThat(event.contractedModules())
        .containsExactlyInAnyOrderElementsOf(
            ModuleCatalogue.initial().stream()
                .filter(module -> module.contracted())
                .map(module -> module.code())
                .toList());

    Correction newAmie =
        new Correction(null, "17H00002", new Classification(null, null), new Location(null, null));
    assertThat(correct(newAmie, AT.plusSeconds(120))).isEqualTo(CorrectionVerdict.SAVED);
    assertThat(pending()).isEmpty();
    assertThat(store.find(ID).orElseThrow().registeredAt()).isEqualTo(AT.plusSeconds(60));
  }
}
