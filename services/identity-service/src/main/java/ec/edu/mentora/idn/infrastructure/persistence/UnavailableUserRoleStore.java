package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableUserRoleStore implements UserRoleStorePort {
  @Override
  public Optional<Set<String>> find(UUID institutionId, UUID userId) {
    throw unavailable();
  }

  @Override
  public void give(UUID institutionId, UUID userId, String role) {
    throw unavailable();
  }

  @Override
  public void take(UUID institutionId, UUID userId, String role) {
    throw unavailable();
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Institution storage is unavailable");
  }
}
