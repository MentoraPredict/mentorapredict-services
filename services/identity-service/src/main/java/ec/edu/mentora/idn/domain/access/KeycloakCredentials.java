package ec.edu.mentora.idn.domain.access;

/** A connection together with the secret of its client, which is never printed. */
public record KeycloakCredentials(KeycloakConnection connection, String secret) {
  @Override
  public String toString() {
    return "KeycloakCredentials[redacted]";
  }
}
