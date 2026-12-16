package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.platform.stereotype.UseCase;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A role can only combine permissions that exist in the catalogue. */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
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
    CustomRole role = valid(UUID.randomUUID(), name, permissions);
    if (role == null) {
      return CreateResult.of(CreateResult.Status.INVALID);
    }
    if (!store.save(institutionId, role)) {
      return CreateResult.of(CreateResult.Status.NAME_TAKEN);
    }
    LOG.info("Custom role created: roleId={} permissions={}", role.id(), role.permissions().size());
    return CreateResult.created(role);
  }

  @Override
  public CreateResult update(
      UUID institutionId, UUID roleId, String name, Collection<String> permissions) {
    List<String> unknown = PermissionCatalogue.unknown(permissions);
    if (!unknown.isEmpty()) {
      return CreateResult.unknownPermissions(unknown);
    }
    CustomRole role = valid(roleId, name, permissions);
    if (role == null) {
      return CreateResult.of(CreateResult.Status.INVALID);
    }
    return switch (store.replace(institutionId, role)) {
      case SAVED -> {
        LOG.info(
            "Custom role changed: roleId={} permissions={}", roleId, role.permissions().size());
        yield CreateResult.updated(role);
      }
      case NOT_FOUND -> CreateResult.of(CreateResult.Status.NOT_FOUND);
      case NAME_TAKEN -> CreateResult.of(CreateResult.Status.NAME_TAKEN);
    };
  }

  @Override
  public DeleteOutcome delete(UUID institutionId, UUID roleId) {
    DeleteOutcome outcome = store.delete(institutionId, roleId);
    if (outcome == DeleteOutcome.DELETED) {
      LOG.info("Custom role deleted: roleId={}", roleId);
    }
    return outcome;
  }

  private static @Nullable CustomRole valid(
      UUID roleId, String name, Collection<String> permissions) {
    try {
      return new CustomRole(roleId, name, Set.copyOf(permissions));
    } catch (IllegalArgumentException invalid) {
      return null;
    }
  }

  @Override
  public List<CustomRole> list(UUID institutionId) {
    return store.findAll(institutionId);
  }
}
