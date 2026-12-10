package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import java.net.URI;

/** Test support: what an administrator would propose for those settings. */
final class KeycloakProposed {
  private KeycloakProposed() {}

  static KeycloakCredentials credentials(KeycloakSettings settings) {
    return credentials(settings, settings.baseUrl());
  }

  static KeycloakCredentials credentials(KeycloakSettings settings, URI publicUrl) {
    return new KeycloakCredentials(
        new KeycloakConnection(
            settings.baseUrl(), publicUrl, settings.realm(), settings.clientId()),
        settings.clientSecret());
  }
}
