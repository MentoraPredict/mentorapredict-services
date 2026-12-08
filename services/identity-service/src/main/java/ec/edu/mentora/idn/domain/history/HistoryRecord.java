package ec.edu.mentora.idn.domain.history;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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

  /** The history of a user keeps identifiers and the user name, never other data of the account. */
  public static HistoryRecord accountLinked(
      UUID userId, UUID authorId, @Nullable String previous, KeycloakAccount account) {
    return new HistoryRecord(
        HistorySubject.user(userId),
        authorId,
        HistoryAction.KEYCLOAK_ACCOUNT_LINKED,
        List.of(
            new FieldChange("keycloakAccount", previous, account.subject()),
            new FieldChange("username", null, account.username())));
  }

  public static HistoryRecord accountUnlinked(UUID userId, UUID authorId, String previous) {
    return new HistoryRecord(
        HistorySubject.user(userId),
        authorId,
        HistoryAction.KEYCLOAK_ACCOUNT_UNLINKED,
        List.of(new FieldChange("keycloakAccount", previous, null)));
  }
}
