package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.ListCustomRolesUseCase;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.domain.CustomRole;
import java.util.List;
import java.util.UUID;

public final class ListCustomRoles implements ListCustomRolesUseCase {
  private final CustomRoleStore store;

  public ListCustomRoles(CustomRoleStore store) {
    this.store = store;
  }

  @Override
  public List<CustomRole> execute(UUID institutionId) {
    return store.findAll(institutionId);
  }
}
