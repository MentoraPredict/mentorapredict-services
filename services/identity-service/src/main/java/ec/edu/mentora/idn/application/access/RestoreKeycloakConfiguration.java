package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import ec.edu.mentora.idn.application.port.in.access.RestoreKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.out.provider.InstallationKeycloakPort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConfigurationStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

@UseCase
public final class RestoreKeycloakConfiguration implements RestoreKeycloakConfigurationUseCase {
  private final KeycloakConfigurationStorePort store;
  private final KeycloakConnectionCheckPort connections;
  private final InstallationKeycloakPort installation;

  private final KeycloakKeeper keeper;

  public RestoreKeycloakConfiguration(
      KeycloakConfigurationStorePort store,
      KeycloakConnectionCheckPort connections,
      InstallationKeycloakPort installation,
      KeycloakKeeper keeper) {
    this.store = store;
    this.connections = connections;
    this.installation = installation;
    this.keeper = keeper;
  }

  @Override
  public KeycloakChangeResult execute(UUID institutionId, boolean confirmed, UUID authorId) {
    var saved = store.find(institutionId);
    if (saved.isEmpty()) {
      return new KeycloakChangeResult.Accepted();
    }
    int stopping = confirmed ? 0 : stopping(institutionId);
    if (stopping > 0) {
      return new KeycloakChangeResult.ConfirmationNeeded(stopping);
    }
    keeper.discard(institutionId, saved.get(), authorId);
    return new KeycloakChangeResult.Accepted();
  }

  /** When the original Keycloak cannot be examined, no account can be promised to keep working. */
  private int stopping(UUID institutionId) {
    var linked = store.linkedSubjects(institutionId);
    if (linked.isEmpty()) {
      return 0;
    }
    var original = installation.credentials();
    return connections.check(original).isPresent()
        ? linked.size()
        : connections.absent(original, linked);
  }
}
