package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleResult;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleResult.Status;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.PermissionCatalogue;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A role can only combine permissions that exist in the catalogue. */
@UseCase
public final class CreateCustomRole implements CreateCustomRoleUseCase {
  private final CustomRoleStorePort store;

  public CreateCustomRole(CustomRoleStorePort store) {
    this.store = store;
  }

  @Override
  public CreateCustomRoleResult execute(
      UUID institutionId, String name, Collection<String> permissions) {
    List<String> unknown = PermissionCatalogue.unknown(permissions);
    if (!unknown.isEmpty()) {
      return CreateCustomRoleResult.unknownPermissions(unknown);
    }
    CustomRole role;
    try {
      role = new CustomRole(UUID.randomUUID(), name, Set.copyOf(permissions));
    } catch (IllegalArgumentException invalid) {
      return CreateCustomRoleResult.of(Status.INVALID);
    }
    try {
      return store.save(institutionId, role)
          ? CreateCustomRoleResult.created(role)
          : CreateCustomRoleResult.of(Status.NAME_TAKEN);
    } catch (IllegalStateException unavailable) {
      return CreateCustomRoleResult.of(Status.UNAVAILABLE);
    }
  }
}
