package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import ec.edu.mentora.platform.stereotype.UseCase;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads, gives and takes the roles of the users. Only roles that exist in the institution can be
 * given. Taking one ends the sessions first: if ending them fails the role stays, so the same
 * request can be repeated and nothing is left half done.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class UserRoles implements UserRoleUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(UserRoles.class);
  private final UserRoleStorePort store;
  private final CustomRoleStorePort customRoles;
  private final SessionRevocationUseCase sessions;

  public UserRoles(
      UserRoleStorePort store, CustomRoleStorePort customRoles, SessionRevocationUseCase sessions) {
    this.store = store;
    this.customRoles = customRoles;
    this.sessions = sessions;
  }

  @Override
  public RolesResult read(UUID institutionId, UUID userId) {
    return store
        .find(institutionId, userId)
        .map(RolesResult::done)
        .orElseGet(() -> RolesResult.of(RolesResult.Status.USER_NOT_FOUND));
  }

  @Override
  public RolesResult assign(UUID institutionId, UUID userId, String role) {
    Set<String> held = store.find(institutionId, userId).orElse(null);
    if (held == null) {
      return RolesResult.of(RolesResult.Status.USER_NOT_FOUND);
    }
    if (!BaseRole.isAssignable(role, customRoles.findAll(institutionId))) {
      return RolesResult.of(RolesResult.Status.UNKNOWN_ROLE);
    }
    store.give(institutionId, userId, role);
    Set<String> now = new HashSet<>(held);
    if (now.add(role)) {
      // Only here: the role is one of the institution, so it is safe to write.
      LOG.info("Role assigned: role={} userId={}", role, userId);
    }
    return RolesResult.done(now);
  }

  @Override
  public RolesResult remove(UUID institutionId, UUID userId, String role) {
    Set<String> held = store.find(institutionId, userId).orElse(null);
    if (held == null) {
      return RolesResult.of(RolesResult.Status.USER_NOT_FOUND);
    }
    return held.contains(role)
        ? take(institutionId, userId, role, held)
        : unchanged(institutionId, role, held);
  }

  private RolesResult take(UUID institutionId, UUID userId, String role, Set<String> held) {
    RevokeUserSessionsResult revocation = sessions.revoke(institutionId, userId);
    if (revocation.status() != RevokeUserSessionsResult.Status.REVOKED) {
      return RolesResult.of(RolesResult.Status.USER_NOT_FOUND);
    }
    store.take(institutionId, userId, role);
    LOG.info("Role removed: role={} userId={}", role, userId);
    Set<String> now = new HashSet<>(held);
    now.remove(role);
    return RolesResult.done(now);
  }

  private RolesResult unchanged(UUID institutionId, String role, Set<String> held) {
    return BaseRole.isAssignable(role, customRoles.findAll(institutionId))
        ? RolesResult.done(held)
        : RolesResult.of(RolesResult.Status.UNKNOWN_ROLE);
  }
}
