package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Test support: the "mentora" realm running in a throwaway Keycloak. */
final class KeycloakTestRealm implements AutoCloseable {
  private static final String SERVICE_CLIENT = "identity-service";

  private final KeycloakContainer keycloak = new KeycloakContainer();
  private final KeycloakTestAdmin admin = new KeycloakTestAdmin(keycloak);

  /** Connection of the service account, with the secret generated on import. */
  KeycloakSettings serviceAccount() {
    return settings(admin.clientSecret(SERVICE_CLIENT));
  }

  KeycloakSettings serviceAccountWithWrongSecret() {
    return settings("not-the-secret");
  }

  UUID createAccountOf(UUID institution) {
    return admin.createUser(Map.of("tid", List.of(institution.toString())));
  }

  UUID createAccountWithoutInstitution() {
    return admin.createUser(Map.of());
  }

  @Override
  public void close() {
    keycloak.close();
  }

  private KeycloakSettings settings(String secret) {
    return new KeycloakSettings(keycloak.url(), "mentora", SERVICE_CLIENT, secret);
  }
}
