package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult;
import ec.edu.mentora.idn.application.port.in.CreateCustomRoleResult.Status;
import ec.edu.mentora.idn.application.port.in.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.domain.CustomRole;
import ec.edu.mentora.idn.domain.PermissionCatalogue;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A role can only combine permissions that exist in the catalogue. */
public final class CreateCustomRole implements CreateCustomRoleUseCase {
  private final CustomRoleStore store;

  public CreateCustomRole(CustomRoleStore store) {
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
