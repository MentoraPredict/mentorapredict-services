package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.ExternalIdentity;
import java.util.Optional;
import java.util.UUID;

/** Tells which user a provider is vouching for, once it has authenticated somebody. */
public interface ResolveExternalIdentityUseCase {
  /**
   * The user of the institution, or empty when nobody linked that identity: authenticating with a
   * provider is not enough to get in.
   *
   * @throws ServiceUnavailableException when the identities cannot be read, so nobody gets in
   *     either
   */
  Optional<UUID> execute(UUID institutionId, ExternalIdentity identity);
}
