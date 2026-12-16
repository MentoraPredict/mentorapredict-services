package ec.edu.mentora.idn.application.port.out.emergency;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The emergency accounts of each institution and the record of their use. Every method may fail
 * with {@link ServiceUnavailableException} when the storage cannot answer.
 */
public interface EmergencyAccountStorePort {
  Optional<EmergencyAccount> find(UUID institutionId, EmergencyUsername username);

  /** Tells whether the institution already has an emergency administrator who can sign in. */
  boolean hasActive(UUID institutionId);

  /**
   * Tells whether that account is an emergency administrator of the institution who can sign in.
   */
  boolean isActive(UUID institutionId, UUID accountId);

  /** Creates the account or replaces what was kept of it. */
  void save(UUID institutionId, EmergencyAccount account);

  void record(UUID institutionId, EmergencyUse use);

  /** Runs the operation atomically and one at a time for that username. */
  <T> T inTransaction(UUID institutionId, String username, Supplier<T> operation);
}
