package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A role can only combine permissions that exist in the catalogue. */
@UseCase
public final class CustomRoles implements CustomRoleUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(CustomRoles.class);
  private final CustomRoleStorePort store;

  public CustomRoles(CustomRoleStorePort store) {
    this.store = store;
  }

  @Override
  public CreateResult create(UUID institutionId, String name, Collection<String> permissions) {
    List<String> unknown = PermissionCatalogue.unknown(permissions);
    if (!unknown.isEmpty()) {
      return CreateResult.unknownPermissions(unknown);
    }
    CustomRole role;
    try {
      role = new CustomRole(UUID.randomUUID(), name, Set.copyOf(permissions));
    } catch (IllegalArgumentException invalid) {
      return CreateResult.of(CreateResult.Status.INVALID);
    }
    if (!store.save(institutionId, role)) {
      return CreateResult.of(CreateResult.Status.NAME_TAKEN);
    }
    LOG.info("Custom role created: roleId={} permissions={}", role.id(), role.permissions().size());
    return CreateResult.created(role);
  }

  @Override
  public List<CustomRole> list(UUID institutionId) {
    return store.findAll(institutionId);
  }
}
