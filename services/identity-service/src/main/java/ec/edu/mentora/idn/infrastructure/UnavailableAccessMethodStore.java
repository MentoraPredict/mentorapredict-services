package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableAccessMethodStore implements AccessMethodStore {
  @Override
  public Optional<AccessMethods> find(UUID institutionId) {
    throw unavailable();
  }

  @Override
  public void save(UUID institutionId, AccessMethods methods) {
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
