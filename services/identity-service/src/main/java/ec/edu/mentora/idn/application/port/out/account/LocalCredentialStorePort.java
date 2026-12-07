package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.LocalCredential;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Reads and updates the credentials of the local accounts. A credential that is read stays locked
 * until the transaction ends, so its password cannot be tried in parallel. Every method may fail
 * with {@link ServiceUnavailableException} when the storage cannot answer.
 */
public interface LocalCredentialStorePort {
  <T> T inTransaction(UUID institutionId, Supplier<T> operation);

  Optional<LocalCredential> findByUsername(UUID institutionId, String username);

  Optional<LocalCredential> findByUser(UUID institutionId, UUID userId);

  /** Saves the password, whether it is temporary and the failures in a row. */
  void save(UUID institutionId, LocalCredential credential);
}
