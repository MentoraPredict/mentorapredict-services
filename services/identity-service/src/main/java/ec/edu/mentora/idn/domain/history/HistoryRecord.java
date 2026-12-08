package ec.edu.mentora.idn.domain.history;

import java.util.List;
import java.util.UUID;

/** A change about to be written in the history, in the same transaction that makes it. */
public record HistoryRecord(
    HistorySubject subject, UUID authorId, HistoryAction action, List<FieldChange> changes) {
  public HistoryRecord {
    changes = List.copyOf(changes);
  }

  public static HistoryRecord keycloakSaved(
      UUID institutionId, UUID authorId, List<FieldChange> changes) {
    return new HistoryRecord(
        HistorySubject.keycloakConfiguration(institutionId),
        authorId,
        HistoryAction.KEYCLOAK_SAVED,
        changes);
  }

  public static HistoryRecord keycloakRestored(
      UUID institutionId, UUID authorId, List<FieldChange> changes) {
    return new HistoryRecord(
        HistorySubject.keycloakConfiguration(institutionId),
        authorId,
        HistoryAction.KEYCLOAK_RESTORED,
        changes);
  }
}
