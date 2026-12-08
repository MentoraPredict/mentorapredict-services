package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableAccessProviderStore implements AccessProviderStorePort {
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
