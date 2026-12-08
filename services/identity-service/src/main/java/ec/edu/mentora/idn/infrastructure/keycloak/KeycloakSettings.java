package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.URI;
import java.util.Objects;

/**
 * Connection of the service account to a Keycloak realm. The client secret must come from the
 * environment: never from a file of the repository.
 */
public record KeycloakSettings(URI baseUrl, String realm, String clientId, String clientSecret) {

  /** A blank secret disables service account requests until credentials are configured. */
  public KeycloakSettings {
    Objects.requireNonNull(baseUrl);
    requireText(realm, "realm");
    requireText(clientId, "clientId");
    Objects.requireNonNull(clientSecret);
  }

  /** Leaves the secret out, so it cannot reach a log by accident. */
  @Override
  public String toString() {
    return "KeycloakSettings[baseUrl="
        + baseUrl
        + ", realm="
        + realm
        + ", clientId="
        + clientId
        + "]";
  }

  private static void requireText(String value, String name) {
    if (Objects.requireNonNull(value, name).isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
