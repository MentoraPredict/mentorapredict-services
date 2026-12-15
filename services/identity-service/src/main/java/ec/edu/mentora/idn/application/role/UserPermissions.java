package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads, gives, denies and removes the direct permissions of the users. A change that takes access
 * away ends the sessions first: if ending them fails nothing changes, so the same request can be
 * repeated.
 */
@UseCase
public final class UserPermissions implements UserPermissionUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(UserPermissions.class);
  private static final int ATTEMPTS = 3;
  private final UserRoleStorePort store;
  private final SessionRevocationUseCase sessions;
  private final UserIdentityStorePort identities;

  public UserPermissions(
      UserRoleStorePort store,
      SessionRevocationUseCase sessions,
      UserIdentityStorePort identities) {
    this.store = store;
    this.sessions = sessions;
    this.identities = identities;
  }

  @Override
  public DirectPermissionsResult read(UUID institutionId, UUID userId) {
    return store
        .findDirect(institutionId, userId)
        .map(DirectPermissionsResult::done)
        .orElseGet(() -> of(DirectPermissionsResult.Status.USER_NOT_FOUND));
  }

  @Override
  public DirectPermissionsResult put(UUID institutionId, UUID userId, Requested requested) {
    Effect effect = requested.effect();
    String permission = requested.permission();
    Set<String> scopes = requested.scopes();
    List<DirectPermission> held = store.findDirect(institutionId, userId).orElse(null);
    if (held == null) {
      return of(DirectPermissionsResult.Status.USER_NOT_FOUND);
    }
    // A custom role and a direct grant may hold the same codes; anything a role has can be denied.
    boolean known =
        effect == Effect.GRANT
            ? PermissionCatalogue.contains(permission)
            : !BaseRolePermissions.ceiling(permission).isEmpty();
    if (!known) {
      return of(DirectPermissionsResult.Status.UNKNOWN_PERMISSION);
    }
    Set<Scope> named =
        BaseRolePermissions.ceiling(permission).stream()
            .filter(scope -> scopes.contains(String.valueOf(scope.code())))
            .collect(Collectors.toUnmodifiableSet());
    // A grant names what it gives; only a denial may leave the scopes out, to take them all.
    if (named.size() != scopes.size() || (effect == Effect.GRANT && named.isEmpty())) {
      return of(DirectPermissionsResult.Status.INVALID_SCOPE);
    }
    if (effect == Effect.DENY && isSelf(institutionId, userId, requested.requestedBy())) {
      return of(DirectPermissionsResult.Status.OWN_PERMISSION);
    }
    return keep(institutionId, userId, new DirectPermission(effect, permission, named), held);
  }

  /** Whether who asks is that user, directly or through the account of Keycloak linked to them. */
  private boolean isSelf(UUID institutionId, UUID userId, UUID requestedBy) {
    return requestedBy.equals(userId)
        || identities
            .findUser(
                institutionId, ReadEffectivePermissions.ownAccount(institutionId, requestedBy))
            .filter(userId::equals)
            .isPresent();
  }

  /**
   * Writes over the value it was decided from, reading again when somebody changed it meanwhile.
   */
  private DirectPermissionsResult keep(
      UUID institutionId, UUID userId, DirectPermission next, List<DirectPermission> read) {
    List<DirectPermission> held = read;
    for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
      DirectPermission previous = find(held, next.effect(), next.permission()).orElse(null);
      if (next.equals(previous)) {
        return DirectPermissionsResult.done(held);
      }
      if (takesAccess(previous, next) && !endSessions(institutionId, userId)) {
        return of(DirectPermissionsResult.Status.USER_NOT_FOUND);
      }
      if (store.keepDirect(institutionId, userId, next, previous)) {
        // Only here: the permission is one of the matrix, so it is safe to write.
        LOG.info(
            "Direct permission set: effect={} permission={} userId={}",
            next.effect(),
            next.permission(),
            userId);
        List<DirectPermission> now = without(held, next.effect(), next.permission());
        now.add(next);
        return DirectPermissionsResult.done(now);
      }
      held = store.findDirect(institutionId, userId).orElse(null);
      if (held == null) {
        return of(DirectPermissionsResult.Status.USER_NOT_FOUND);
      }
    }
    throw new ServiceUnavailableException("The permission is being changed by another request");
  }

  @Override
  public DirectPermissionsResult remove(
      UUID institutionId, UUID userId, Effect effect, String permission) {
    List<DirectPermission> held = store.findDirect(institutionId, userId).orElse(null);
    if (held == null) {
      return of(DirectPermissionsResult.Status.USER_NOT_FOUND);
    }
    if (find(held, effect, permission).isEmpty()) {
      return BaseRolePermissions.ceiling(permission).isEmpty()
          ? of(DirectPermissionsResult.Status.UNKNOWN_PERMISSION)
          : DirectPermissionsResult.done(held);
    }
    // Removing a grant takes access away; removing a denial only gives it back.
    if (effect == Effect.GRANT && !endSessions(institutionId, userId)) {
      return of(DirectPermissionsResult.Status.USER_NOT_FOUND);
    }
    store.dropDirect(institutionId, userId, effect, permission);
    LOG.info(
        "Direct permission removed: effect={} permission={} userId={}", effect, permission, userId);
    return DirectPermissionsResult.done(without(held, effect, permission));
  }

  /** A grant that no longer reaches some scope, or a denial that reaches a new one. */
  private static boolean takesAccess(@Nullable DirectPermission previous, DirectPermission next) {
    if (next.effect() == Effect.GRANT) {
      return previous != null && !next.reach().containsAll(previous.reach());
    }
    return previous == null || !previous.reach().containsAll(next.reach());
  }

  private boolean endSessions(UUID institutionId, UUID userId) {
    return sessions.revoke(institutionId, userId).status()
        == RevokeUserSessionsResult.Status.REVOKED;
  }

  private static Optional<DirectPermission> find(
      List<DirectPermission> held, Effect effect, String permission) {
    return held.stream()
        .filter(one -> one.effect() == effect && one.permission().equals(permission))
        .findFirst();
  }

  private static List<DirectPermission> without(
      List<DirectPermission> held, Effect effect, String permission) {
    List<DirectPermission> others = new ArrayList<>(held);
    others.removeIf(one -> one.effect() == effect && one.permission().equals(permission));
    return others;
  }

  private static DirectPermissionsResult of(DirectPermissionsResult.Status status) {
    return DirectPermissionsResult.of(status);
  }
}
