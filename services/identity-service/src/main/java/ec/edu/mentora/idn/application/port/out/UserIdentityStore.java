package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

/** The external identities linked to the users of each institution. */
public interface UserIdentityStore {
  /**
   * The user of the institution linked to that identity.
   *
   * @throws IllegalStateException when the identities cannot be read
   */
  Optional<UUID> findUser(UUID institutionId, ExternalIdentity identity);
}
