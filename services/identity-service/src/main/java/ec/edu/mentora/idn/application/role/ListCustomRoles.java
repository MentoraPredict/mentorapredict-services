package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.ListCustomRolesUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.UUID;

@UseCase
public final class ListCustomRoles implements ListCustomRolesUseCase {
  private final CustomRoleStorePort store;

  public ListCustomRoles(CustomRoleStorePort store) {
    this.store = store;
  }

  @Override
  public List<CustomRole> execute(UUID institutionId) {
    return store.findAll(institutionId);
  }
}
