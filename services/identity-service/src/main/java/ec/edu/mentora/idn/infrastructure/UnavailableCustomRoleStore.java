package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.domain.CustomRole;
import java.util.List;
import java.util.UUID;

/** Store used when the service starts without a database: every operation reports it is down. */
final class UnavailableCustomRoleStore implements CustomRoleStore {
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
