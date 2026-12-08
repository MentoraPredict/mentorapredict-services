package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;

/** Persisted connection settings. The protected secret must never be returned to clients. */
public record StoredKeycloakConfiguration(KeycloakConnection connection, String protectedSecret) {
  @Override
  public String toString() {
    return "StoredKeycloakConfiguration[redacted]";
  }
}
