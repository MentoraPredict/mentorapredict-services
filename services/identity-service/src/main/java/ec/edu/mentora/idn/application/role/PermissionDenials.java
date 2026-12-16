package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.PermissionDenialUseCase;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Looks up the denials of the person behind a token. A subject that names no user, such as an
 * emergency administrator or an account linked to nobody, has none.
 */
@UseCase
public final class PermissionDenials implements PermissionDenialUseCase {

  private final UserRoleStorePort store;
  private final UserIdentityStorePort identities;

  public PermissionDenials(UserRoleStorePort store, UserIdentityStorePort identities) {
    this.store = store;
    this.identities = identities;
  }

  @Override
  public boolean isDenied(UUID institutionId, UUID subject, String permission) {
    Optional<List<DirectPermission>> held =
        store
            .findDirect(institutionId, subject)
            .or(
                () ->
                    identities
                        .findUser(
                            institutionId,
                            ReadEffectivePermissions.ownAccount(institutionId, subject))
                        .flatMap(user -> store.findDirect(institutionId, user)));
    return held.orElse(List.of()).stream()
        .anyMatch(
            one ->
                one.effect() == DirectPermission.Effect.DENY
                    && one.permission().equals(permission));
  }
}
