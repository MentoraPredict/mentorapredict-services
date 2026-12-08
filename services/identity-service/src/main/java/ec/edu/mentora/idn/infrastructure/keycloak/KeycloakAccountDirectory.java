package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** The accounts of the Keycloak the institution uses at this moment. */
@Component
final class KeycloakAccountDirectory implements KeycloakAccountDirectoryPort {
  private final KeycloakConnections connections;

  KeycloakAccountDirectory(KeycloakConnections connections) {
    this.connections = connections;
  }

  @Override
  public List<KeycloakAccount> search(UUID institutionId, String text) {
    var keycloak = client(institutionId);
    return Stream.concat(
            keycloak.exact("username", text).stream(), keycloak.exact("email", text).stream())
        .distinct()
        .toList();
  }

  /** Keycloak identifies its users with UUIDs, so anything else is no account of it. */
  @Override
  public Optional<KeycloakAccount> find(UUID institutionId, String subject) {
    UUID id;
    try {
      id = UUID.fromString(subject);
    } catch (IllegalArgumentException notAnIdentifier) {
      return Optional.empty();
    }
    return client(institutionId).byId(id);
  }

  private KeycloakDirectoryClient client(UUID institutionId) {
    return new KeycloakDirectoryClient(connections.of(institutionId).settings());
  }
}
