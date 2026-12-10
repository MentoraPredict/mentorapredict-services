package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.util.Optional;
import java.util.Set;

/** Examines a Keycloak before it replaces the one in use. It changes nothing in it. */
public interface KeycloakConnectionCheckPort {
  /** Whether an administrator may point this service to those addresses. */
  boolean permits(KeycloakConnection connection);

  /** Empty when everything this service needs from that Keycloak works. */
  Optional<KeycloakProblem> check(KeycloakCredentials credentials);

  /**
   * How many of those users the realm does not have.
   *
   * @throws ServiceUnavailableException when Keycloak cannot give an answer
   */
  int absent(KeycloakCredentials credentials, Set<String> subjects);
}
