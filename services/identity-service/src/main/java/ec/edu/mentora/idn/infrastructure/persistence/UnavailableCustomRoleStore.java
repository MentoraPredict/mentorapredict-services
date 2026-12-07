package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.UUID;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableCustomRoleStore implements CustomRoleStorePort {
  @Override
  public boolean save(UUID institutionId, CustomRole role) {
    throw unavailable();
  }

  @Override
  public List<CustomRole> findAll(UUID institutionId) {
    throw unavailable();
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Institution storage is unavailable");
  }
}
