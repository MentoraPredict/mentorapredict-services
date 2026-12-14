package ec.edu.mentora.tenant.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.tenant.application.port.in.HistoryUseCase;
import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import ec.edu.mentora.tenant.domain.institution.Institution;
import ec.edu.mentora.tenant.domain.institution.InstitutionProfile;
import ec.edu.mentora.tenant.domain.institution.InstitutionStatus;
import ec.edu.mentora.tenant.domain.institution.ModuleCatalogue;
import ec.edu.mentora.tenant.domain.institution.ModuleChange;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The logo and the history of the institution and of its modules on a real PostgreSQL. */
class JdbcHistoryStoreIT {
  private static final TenantDatabase DATABASE = new TenantDatabase();
  private static final UUID ID = UUID.randomUUID();
  private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");
  private static JdbcInstitutionStore institutions;
  private static JdbcHistoryStore history;

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
    institutions = new JdbcInstitutionStore(DATABASE.application());
    history = new JdbcHistoryStore(DATABASE.application());
    institutions.install(
        new Institution(ID, InstitutionProfile.named("Colegio"), InstitutionStatus.ACTIVE),
        ModuleCatalogue.initial());
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void aLogoIsKeptAndRemovedAndTheHistoryNamesTheFieldWithoutItsValue() {
    UUID author = UUID.randomUUID();

    institutions.replaceLogo(ID, "https://example.org/logo.png", author, AT);
    assertThat(institutions.logo(ID)).contains("https://example.org/logo.png");
    institutions.replaceLogo(ID, null, author, AT.plusSeconds(1));
    assertThat(institutions.logo(ID)).isEmpty();
    history.note(ID, HistoryUseCase.INSTITUTION, author, "Cambio de imagen");

    List<HistoryEntry> entries = history.latest(ID, HistoryUseCase.INSTITUTION);
    assertThat(entries).hasSize(3);
    assertThat(entries.getFirst().note()).isEqualTo("Cambio de imagen");
    assertThat(entries.get(1).changes())
        .containsExactly(new HistoryEntry.Change("logo", null, null));
  }

  @Test
  void theHistoryOfAModuleSaysHowItChangedAndOnlyOfThatModule() {
    UUID author = UUID.randomUUID();

    institutions.switchModule(ID, new ModuleChange("MOD-05", false, author, AT));

    assertThat(history.latest(ID, "MOD-05"))
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.action()).isEqualTo(HistoryEntry.Action.MODULE_UPDATED);
              assertThat(entry.authorId()).isEqualTo(author);
              assertThat(entry.changes())
                  .containsExactly(new HistoryEntry.Change("enabled", "Activo", "Desactivado"));
            });
    assertThat(history.latest(ID, "MOD-04")).isEmpty();
  }
}
