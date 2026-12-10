package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.KeycloakAccount.FirstLinkOutcome;
import java.util.UUID;

/**
 * Links the first administrator with its Keycloak account. Without it nobody could do it: linking
 * asks for a signed-in administrator, and a password alone does not sign one in.
 */
public interface LinkFirstAdministratorUseCase {

  /**
   * Only an administrative account that was never linked is linked, so an administrator who removes
   * the link keeps it removed.
   *
   * @throws ec.edu.mentora.idn.application.ServiceUnavailableException when Keycloak or the history
   *     cannot answer
   */
  FirstLinkOutcome execute(UUID institutionId, String username, String keycloakUsername);
}
