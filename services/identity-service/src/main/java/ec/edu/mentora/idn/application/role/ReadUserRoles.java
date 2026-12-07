package ec.edu.mentora.idn.application.role;

import ec.edu.mentora.idn.application.port.in.role.ReadUserRolesUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserRolesResult;
import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** Reads what the institution has assigned. */
@UseCase
public final class ReadUserRoles implements ReadUserRolesUseCase {
  private final UserRoleStorePort store;

  public ReadUserRoles(UserRoleStorePort store) {
    this.store = store;
  }

  @Override
  public UserRolesResult execute(UUID institutionId, UUID userId) {
    try {
      return store
          .find(institutionId, userId)
          .map(UserRolesResult::done)
          .orElseGet(() -> UserRolesResult.of(UserRolesResult.Status.USER_NOT_FOUND));
    } catch (IllegalStateException unavailable) {
      return UserRolesResult.of(UserRolesResult.Status.UNAVAILABLE);
    }
  }
}
