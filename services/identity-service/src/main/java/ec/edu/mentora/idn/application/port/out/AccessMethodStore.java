package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Stores the access methods of each institution without exposing the persistence technology. */
public interface AccessMethodStore {
  /** Returns the saved configuration, or nothing when the institution never saved one. */
  Optional<AccessMethods> find(UUID institutionId);

  /** Replaces the configuration of the institution. */
  void save(UUID institutionId, AccessMethods methods);

  /** Runs the operation as one transaction, one institution at a time. */
  <T> T inTransaction(UUID institutionId, Supplier<T> operation);
}
