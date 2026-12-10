package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The accounts of the Keycloak an institution uses. It changes nothing in them. */
public interface KeycloakAccountDirectoryPort {
  /**
   * The accounts whose user name or email is exactly that text.
   *
   * @throws ServiceUnavailableException when Keycloak cannot give an answer
   */
  List<KeycloakAccount> search(UUID institutionId, String text);

  /**
   * The account with that identifier.
   *
   * @throws ServiceUnavailableException when Keycloak cannot give an answer
   */
  Optional<KeycloakAccount> find(UUID institutionId, String subject);
}
