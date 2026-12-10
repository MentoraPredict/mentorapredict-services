package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.ProviderSecretProtectionPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** What the administrator saved, or else what the installation was started with. */
@Component
final class KeycloakConfigurationResolver implements KeycloakConnections {
  private final KeycloakConfigurationStorePort store;
  private final ProviderSecretProtectionPort secrets;
  private final KeycloakSettings defaults;
  private final KeycloakPublicAddress defaultAddress;

  KeycloakConfigurationResolver(
      KeycloakConfigurationStorePort store,
      ProviderSecretProtectionPort secrets,
      KeycloakSettings defaults,
      KeycloakPublicAddress defaultAddress) {
    this.store = store;
    this.secrets = secrets;
    this.defaults = defaults;
    this.defaultAddress = defaultAddress;
  }

  @Override
  public Resolved of(UUID institutionId) {
    return store
        .find(institutionId)
        .map(
            saved -> {
              var connection = saved.connection();
              return new Resolved(
                  KeycloakSettings.of(
                      new KeycloakCredentials(
                          connection, secrets.recover(institutionId, saved.protectedSecret()))),
                  new KeycloakPublicAddress(connection.publicUrl()));
            })
        .orElseGet(() -> new Resolved(defaults, defaultAddress));
  }
}
