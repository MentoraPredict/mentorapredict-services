package ec.edu.mentora.idn.domain.history;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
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

  public static HistoryRecord providerCreated(UUID providerId, UUID authorId, String name) {
    return new HistoryRecord(
        HistorySubject.accessProvider(providerId),
        authorId,
        HistoryAction.PROVIDER_CREATED,
        List.of(new FieldChange("name", null, name)));
  }

  public static HistoryRecord providerUpdated(
      UUID providerId, UUID authorId, List<FieldChange> changes) {
    return new HistoryRecord(
        HistorySubject.accessProvider(providerId),
        authorId,
        HistoryAction.PROVIDER_UPDATED,
        changes);
  }

  /** Names and photos are personal data: only which of them changed is written down. */
  public static HistoryRecord userProfileChanged(UUID userId, UUID authorId, List<String> fields) {
    return new HistoryRecord(
        HistorySubject.user(userId),
        authorId,
        HistoryAction.USER_PROFILE_CHANGED,
        fields.stream().map(FieldChange::hidden).toList());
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
    KEYCLOAK_ACCOUNT_UNLINKED,
    USER_PROFILE_CHANGED,
    PROVIDER_CREATED,
    PROVIDER_UPDATED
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
      USER,
      ACCESS_PROVIDER
    }

    /** An institution has one configuration, so its identifier names it. */
    public static HistorySubject keycloakConfiguration(UUID institutionId) {
      return new HistorySubject(Type.KEYCLOAK_CONFIGURATION, institutionId);
    }

    public static HistorySubject accessProvider(UUID providerId) {
      return new HistorySubject(Type.ACCESS_PROVIDER, providerId);
    }

    public static HistorySubject user(UUID userId) {
      return new HistorySubject(Type.USER, userId);
    }
  }

  public record HistoryEntry(UUID id, Instant at, HistoryAuthor author, HistoryContent content) {}
}
