package ec.edu.mentora.idn.application.port.out.account;

import java.util.UUID;

/** Confirms an account of an institution through the configured identity provider. */
public interface AccountLookupPort {
  /**
   * Whether the account exists and belongs to the institution.
   *
   * <p>Implementations must fail with an exception when the provider cannot answer, so that nothing
   * is linked without a confirmation.
   */
  boolean existsInInstitution(UUID institutionId, UUID accountId);
}
