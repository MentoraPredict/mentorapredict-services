package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyUsername;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableEmergencyAccountStore implements EmergencyAccountStorePort {
  @Override
  public Optional<EmergencyAccount> find(UUID institutionId, EmergencyUsername username) {
    throw unavailable();
  }

  @Override
  public boolean hasActive(UUID institutionId) {
    throw unavailable();
  }

  @Override
  public void save(UUID institutionId, EmergencyAccount account) {
    throw unavailable();
  }

  @Override
  public void record(UUID institutionId, EmergencyUse use) {
    throw unavailable();
  }

  @Override
  public <T> T inTransaction(UUID institutionId, String username, Supplier<T> operation) {
    throw unavailable();
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Institution storage is unavailable");
  }
}
