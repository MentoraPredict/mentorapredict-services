package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.ReadKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.StoredKeycloakConfiguration;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

@UseCase
public final class ReadKeycloakConfiguration implements ReadKeycloakConfigurationUseCase {
  private final KeycloakConfigurationStorePort store;

  public ReadKeycloakConfiguration(KeycloakConfigurationStorePort store) {
    this.store = store;
  }

  @Override
  public Optional<KeycloakConnection> execute(UUID institutionId) {
    return store.find(institutionId).map(StoredKeycloakConfiguration::connection);
  }
}
