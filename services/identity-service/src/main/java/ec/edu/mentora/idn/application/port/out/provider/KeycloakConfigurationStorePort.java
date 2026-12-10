package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Stores the Keycloak configuration of an institution; the secret is already encrypted. */
public interface KeycloakConfigurationStorePort {
  Optional<StoredKeycloakConfiguration> find(UUID institutionId);

  /** Writes the configuration and its history together, or neither. */
  void save(UUID institutionId, StoredKeycloakConfiguration configuration, HistoryRecord record);

  /** Removes what was saved. */
  void discard(UUID institutionId, HistoryRecord record);

  /** The identifiers Keycloak gave to the users of the institution that sign in with it. */
  Set<String> linkedSubjects(UUID institutionId);

  /** Persisted connection settings. The protected secret must never be returned to clients. */
  record StoredKeycloakConfiguration(KeycloakConnection connection, String protectedSecret) {
    @Override
    public String toString() {
      return "StoredKeycloakConfiguration[redacted]";
    }
  }
}
