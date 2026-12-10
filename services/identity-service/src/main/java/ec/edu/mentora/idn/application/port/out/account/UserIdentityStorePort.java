package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

/** The external identities linked to the users of each institution. */
public interface UserIdentityStorePort {
  /**
   * The user of the institution linked to that identity.
   *
   * @throws ServiceUnavailableException when the identities cannot be read
   */
  Optional<UUID> findUser(UUID institutionId, ExternalIdentity identity);

  /**
   * The identifier that provider knows the user by, when the user is linked to it.
   *
   * @throws ServiceUnavailableException when the identities cannot be read
   */
  Optional<String> findSubject(UUID institutionId, UUID userId, UUID providerId);
}
