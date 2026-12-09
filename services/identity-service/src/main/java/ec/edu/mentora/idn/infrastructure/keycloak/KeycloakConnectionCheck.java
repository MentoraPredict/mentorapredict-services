package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.KeycloakConnectionCheckPort;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakProblem;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Runs the checks in order and reports the first one that fails. */
@Component
final class KeycloakConnectionCheck implements KeycloakConnectionCheckPort {
  private final KeycloakAddressPolicy addresses;
  private final KeycloakRealmProbe realm;
  private final KeycloakServiceAccountProbe serviceAccount;
  private final KeycloakCallbackProbe callback;

  KeycloakConnectionCheck(
      KeycloakAddressPolicy addresses,
      KeycloakRealmProbe realm,
      KeycloakServiceAccountProbe serviceAccount,
      KeycloakCallbackProbe callback) {
    this.addresses = addresses;
    this.realm = realm;
    this.serviceAccount = serviceAccount;
    this.callback = callback;
  }

  @Override
  public boolean permits(KeycloakConnection connection) {
    return addresses.permits(connection);
  }

  @Override
  public Optional<KeycloakProblem> check(KeycloakCredentials credentials) {
    return realm
        .examine(credentials)
        .or(() -> serviceAccount.examine(credentials))
        .or(() -> callback.examine(credentials));
  }

  @Override
  public int absent(KeycloakCredentials credentials, Set<String> subjects) {
    return new KeycloakRealmUsers().absent(credentials, subjects);
  }
}
