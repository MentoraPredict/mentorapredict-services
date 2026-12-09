package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationChange;
import ec.edu.mentora.idn.interfaces.rest.model.KeycloakConfigurationView;
import java.util.Objects;

final class KeycloakConfigurationMapper {
  private KeycloakConfigurationMapper() {}

  static KeycloakCredentials credentials(KeycloakConfigurationChange change) {
    return new KeycloakCredentials(
        new KeycloakConnection(
            change.getBaseUrl(), change.getPublicUrl(), change.getRealm(), change.getClientId()),
        Objects.requireNonNullElse(change.getSecret(), ""));
  }

  static KeycloakConfigurationView view(KeycloakConnection connection) {
    return new KeycloakConfigurationView(
        connection.baseUrl(), connection.publicUrl(), connection.realm(), connection.clientId());
  }
}
