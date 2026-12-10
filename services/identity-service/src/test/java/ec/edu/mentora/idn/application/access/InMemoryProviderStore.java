package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Test support: keeps the providers in memory, and can pretend the database is down. */
final class InMemoryProviderStore implements AccessProviderStorePort {
  private final Map<UUID, AccessProviders> saved = new HashMap<>();
  private boolean down;

  void goDown() {
    down = true;
  }

  @Override
  public Optional<AccessProviders> find(UUID institutionId) {
    check();
    return Optional.ofNullable(saved.get(institutionId));
  }

  @Override
  public void save(UUID institutionId, AccessProviders providers) {
    check();
    saved.put(institutionId, providers);
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    check();
    return operation.get();
  }

  private void check() {
    if (down) {
      throw new ServiceUnavailableException("Institution storage is unavailable");
    }
  }
}
