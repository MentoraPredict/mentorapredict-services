package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.AccessProviderStore;
import ec.edu.mentora.idn.domain.AccessProviders;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableAccessProviderStore implements AccessProviderStore {
  @Override
  public Optional<AccessProviders> find(UUID institutionId) {
    throw unavailable();
  }

  @Override
  public void save(UUID institutionId, AccessProviders providers) {
    throw unavailable();
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    throw unavailable();
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Institution storage is unavailable");
  }
}
