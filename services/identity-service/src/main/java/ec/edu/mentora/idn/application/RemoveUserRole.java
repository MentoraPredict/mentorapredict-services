package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.RemoveUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.in.UserRolesResult;
import ec.edu.mentora.idn.application.port.out.CustomRoleStore;
import ec.edu.mentora.idn.application.port.out.UserRoleStore;
import ec.edu.mentora.idn.domain.BaseRole;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Ends the sessions before taking the role away. If ending them fails the role stays, so the same
 * request can be repeated and nothing is left half done.
 */
public final class RemoveUserRole implements RemoveUserRoleUseCase {
  private final UserRoleStore store;
  private final CustomRoleStore customRoles;
  private final RevokeUserSessionsUseCase sessions;

  public RemoveUserRole(
      UserRoleStore store, CustomRoleStore customRoles, RevokeUserSessionsUseCase sessions) {
    this.store = store;
    this.customRoles = customRoles;
    this.sessions = sessions;
  }

  @Override
  public UserRolesResult execute(UUID institutionId, UUID userId, String role) {
    try {
      Set<String> held = store.find(institutionId, userId).orElse(null);
      if (held == null) {
        return UserRolesResult.of(UserRolesResult.Status.USER_NOT_FOUND);
      }
      return held.contains(role)
          ? take(institutionId, userId, role, held)
          : unchanged(institutionId, role, held);
    } catch (IllegalStateException unavailable) {
      return UserRolesResult.of(UserRolesResult.Status.UNAVAILABLE);
    }
  }

  private UserRolesResult take(UUID institutionId, UUID userId, String role, Set<String> held) {
    RevokeUserSessionsResult revocation = sessions.execute(institutionId, userId);
    if (revocation.status() != RevokeUserSessionsResult.Status.REVOKED) {
      return UserRolesResult.of(UserRolesResult.Status.UNAVAILABLE);
    }
    store.take(institutionId, userId, role);
    Set<String> now = new HashSet<>(held);
    now.remove(role);
    return UserRolesResult.done(now);
  }

  private UserRolesResult unchanged(UUID institutionId, String role, Set<String> held) {
    return BaseRole.isAssignable(role, customRoles.findAll(institutionId))
        ? UserRolesResult.done(held)
        : UserRolesResult.of(UserRolesResult.Status.UNKNOWN_ROLE);
  }
}
