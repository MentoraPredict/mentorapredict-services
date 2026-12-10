package ec.edu.mentora.idn.domain.history;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import java.util.Objects;
import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAction;
import java.time.Instant;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAuthor;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryContent;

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

  /** One value that changed. Secrets are recorded without any value. */
  public record FieldChange(String field, @Nullable String before, @Nullable String after) {

    /** A field whose value must never be written down. */
    public static FieldChange hidden(String field) {
      return new FieldChange(field, null, null);
    }

    public boolean differs() {
      return !Objects.equals(before, after);
    }
  }

  /** What was done to a record. */
  public enum HistoryAction {
    KEYCLOAK_SAVED,
    KEYCLOAK_RESTORED,
    KEYCLOAK_ACCOUNT_LINKED,
    KEYCLOAK_ACCOUNT_UNLINKED
  }

  /** Who did it. The name is the local user name, when the author has one. */
  public record HistoryAuthor(UUID userId, @Nullable String username) {}

  /** Either a change, with its action, or a note someone wrote. */
  public record HistoryContent(
      @Nullable HistoryAction action, List<FieldChange> changes, @Nullable String note) {
    public HistoryContent {
      changes = List.copyOf(changes);
    }
  }

  /** The record a history belongs to. */
  public record HistorySubject(Type type, UUID id) {
    public enum Type {
      KEYCLOAK_CONFIGURATION,
      USER
    }

    /** An institution has one configuration, so its identifier names it. */
    public static HistorySubject keycloakConfiguration(UUID institutionId) {
      return new HistorySubject(Type.KEYCLOAK_CONFIGURATION, institutionId);
    }

    public static HistorySubject user(UUID userId) {
      return new HistorySubject(Type.USER, userId);
    }
  }

  public record HistoryEntry(UUID id, Instant at, HistoryAuthor author, HistoryContent content) {}
}
