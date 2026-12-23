package ec.edu.mentora.idn.application.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.out.history.HistoryStorePort;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAction;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The history of changes and notes, and what each recorded change says. */
class KeepHistoryTest {
  private final HistoryStorePort store = mock(HistoryStorePort.class);
  private final KeepHistory history = new KeepHistory(store);
  private final UUID institution = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final UUID subjectId = UUID.randomUUID();

  @Test
  void aNoteIsKeptWithoutItsSurroundingSpaces() {
    HistorySubject subject = HistorySubject.user(subjectId);

    history.note(institution, subject, author, "  reviewed  ");

    verify(store).note(institution, subject, author, "reviewed");
  }

  @Test
  void theEntriesOfASubjectComeFromTheStore() {
    HistorySubject subject = HistorySubject.accessProvider(subjectId);
    when(store.latest(institution, subject)).thenReturn(List.of());

    assertThat(history.latest(institution, subject)).isEmpty();
    verify(store).latest(institution, subject);
  }

  @Test
  void theRecordsOfAProviderSayWhatWasDoneToIt() {
    HistoryRecord created = HistoryRecord.providerCreated(subjectId, author, "Keycloak");
    HistoryRecord updated =
        HistoryRecord.providerUpdated(
            subjectId, author, List.of(new FieldChange("enabled", "true", "false")));

    assertThat(created.action()).isEqualTo(HistoryAction.PROVIDER_CREATED);
    assertThat(created.subject()).isEqualTo(HistorySubject.accessProvider(subjectId));
    assertThat(created.changes()).containsExactly(new FieldChange("name", null, "Keycloak"));
    assertThat(updated.action()).isEqualTo(HistoryAction.PROVIDER_UPDATED);
    assertThat(updated.changes()).allMatch(FieldChange::differs);
  }

  @Test
  void aProfileChangeNamesTheFieldsButNotTheirValues() {
    HistoryRecord record = HistoryRecord.userProfileChanged(subjectId, author, List.of("surname"));

    assertThat(record.changes()).containsExactly(FieldChange.hidden("surname"));
    assertThat(FieldChange.hidden("surname").differs()).isFalse();
  }
}
