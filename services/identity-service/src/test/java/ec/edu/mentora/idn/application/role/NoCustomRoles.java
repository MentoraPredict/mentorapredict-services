package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.UUID;

/** An institution that has not defined roles of its own. */
final class NoCustomRoles implements CustomRoleStorePort {
  @Override
  public boolean save(UUID institutionId, CustomRole role) {
    throw new UnsupportedOperationException();
  }

  @Override
  public List<CustomRole> findAll(UUID institutionId) {
    return List.of();
  }
}
