package ec.edu.mentora.idn.domain.history;

import java.util.UUID;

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
