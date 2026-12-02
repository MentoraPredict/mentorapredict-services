package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.AssignUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.UserRolesResult;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.application.port.out.UserRoleStore;
import ec.edu.mentora.idn.domain.BaseRole;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Only roles that exist in the institution can be given. */
public final class AssignUserRole implements AssignUserRoleUseCase {
  private final UserRoleStore store;
  private final CustomRoleStore customRoles;

  public AssignUserRole(UserRoleStore store, CustomRoleStore customRoles) {
    this.store = store;
    this.customRoles = customRoles;
  }

  @Override
  public UserRolesResult execute(UUID institutionId, UUID userId, String role) {
    try {
      return assign(institutionId, userId, role);
    } catch (IllegalStateException unavailable) {
      return UserRolesResult.of(UserRolesResult.Status.UNAVAILABLE);
    }
  }

  private UserRolesResult assign(UUID institutionId, UUID userId, String role) {
    Set<String> held = store.find(institutionId, userId).orElse(null);
    if (held == null) {
      return UserRolesResult.of(UserRolesResult.Status.USER_NOT_FOUND);
    }
    if (!BaseRole.isAssignable(role, customRoles.findAll(institutionId))) {
      return UserRolesResult.of(UserRolesResult.Status.UNKNOWN_ROLE);
    }
    store.give(institutionId, userId, role);
    Set<String> now = new HashSet<>(held);
    now.add(role);
    return UserRolesResult.done(now);
  }
}
