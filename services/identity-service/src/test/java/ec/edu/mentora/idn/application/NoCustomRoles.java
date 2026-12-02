package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.domain.CustomRole;
import java.util.List;
import java.util.UUID;

/** An institution that has not defined roles of its own. */
final class NoCustomRoles implements CustomRoleStore {
  @Override
  public boolean save(UUID institutionId, CustomRole role) {
    throw new UnsupportedOperationException();
  }

  @Override
  public List<CustomRole> findAll(UUID institutionId) {
    return List.of();
  }
}
