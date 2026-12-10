package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import org.springframework.stereotype.Component;

/** The Keycloak given by the settings of the installation. */
@Component
final class InstallationKeycloak implements InstallationKeycloakPort {
  private final KeycloakSettings settings;
  private final KeycloakPublicAddress address;

  InstallationKeycloak(KeycloakSettings settings, KeycloakPublicAddress address) {
    this.settings = settings;
    this.address = address;
  }

  @Override
  public KeycloakCredentials credentials() {
    return new KeycloakCredentials(
        new KeycloakConnection(
            settings.baseUrl(), address.url(), settings.realm(), settings.clientId()),
        settings.clientSecret());
  }
}
