package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.application.port.out.provider.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import java.net.URI;
import org.mockito.Mockito;

/** Fictitious Keycloak configurations. */
final class KeycloakFixtures {
  private KeycloakFixtures() {}

  static KeycloakKeeper keeper(
      KeycloakConfigurationStorePort store, ProviderSecretProtectionPort protection) {
    return new KeycloakKeeper(store, protection, Mockito.mock(InstallationKeycloakPort.class));
  }

  static KeycloakCredentials proposal(String address, String secret) {
    return new KeycloakCredentials(connection(address), secret);
  }

  /** What is stored once the secret of {@code address} is sealed. */
  static StoredKeycloakConfiguration stored(String address) {
    return new StoredKeycloakConfiguration(connection(address), "sealed");
  }

  private static KeycloakConnection connection(String address) {
    URI url = URI.create(address);
    return new KeycloakConnection(url, url, "school", "identity-service");
  }
}
