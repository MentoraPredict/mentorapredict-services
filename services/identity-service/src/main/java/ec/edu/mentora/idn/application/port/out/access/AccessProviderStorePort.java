package ec.edu.mentora.idn.application.port.out.access;

import ec.edu.mentora.idn.domain.access.AccessProviders;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Stores the access providers of each institution without exposing the persistence technology. */
public interface AccessProviderStorePort {

  /** Returns the saved providers, or nothing when the institution never saved any. */
  Optional<AccessProviders> find(UUID institutionId);

  /** Saves every provider with its position. Providers are never removed. */
  void save(UUID institutionId, AccessProviders providers);

  /** Runs the operation as one transaction, one institution at a time. */
  <T> T inTransaction(UUID institutionId, Supplier<T> operation);
}
