package ec.edu.mentora.tenant.application.institution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.tenant.application.port.out.HistoryStorePort;
import ec.edu.mentora.tenant.application.port.out.InstitutionStorePort;
import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Changing the logo and writing notes in the history. */
class InstitutionChangesTest {
  private static final Instant NOW = Instant.parse("2026-12-11T15:00:00Z");

  private final InstitutionStorePort store = mock(InstitutionStorePort.class);
  private final ManageInstitution institution =
      new ManageInstitution(store, Clock.fixed(NOW, ZoneOffset.UTC));
  private final UUID id = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();

  @Test
  void anEmptyLogoRemovesItAndAnImageReplacesIt() {
    institution.changeLogo(id, author, "");
    institution.changeLogo(id, author, "https://example.test/a.png");

    verify(store).replaceLogo(id, null, author, NOW);
    verify(store).replaceLogo(id, "https://example.test/a.png", author, NOW);
  }

  @Test
  void anAddressThatIsNotSecureIsRefused() {
    assertThatThrownBy(() -> institution.changeLogo(id, author, "http://example.test/a.png"))
        .isInstanceOf(IllegalArgumentException.class);
    verify(store, never()).replaceLogo(any(), any(), any(), any());
  }

  @Test
  void aNoteIsKeptTrimmedAndTheHistoryComesFromTheStore() {
    HistoryStorePort historyStore = mock(HistoryStorePort.class);
    KeepHistory history = new KeepHistory(historyStore);
    List<HistoryEntry.Change> changes = new ArrayList<>();
    changes.add(new HistoryEntry.Change("name", "a", "b"));
    HistoryEntry entry =
        new HistoryEntry(
            UUID.randomUUID(), NOW, author, HistoryEntry.Action.INSTITUTION_UPDATED, changes, null);
    changes.clear();
    when(historyStore.latest(id, "institution")).thenReturn(List.of(entry));

    history.note(id, "institution", author, "  checked ");

    verify(historyStore).note(id, "institution", author, "checked");
    assertThat(history.latest(id, "institution")).containsExactly(entry);
    assertThat(entry.changes()).hasSize(1);
  }
}
