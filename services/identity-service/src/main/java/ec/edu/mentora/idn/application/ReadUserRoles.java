package ec.edu.mentora.idn.application;

import ec.edu.mentora.idn.application.port.in.ReadUserRolesUseCase;
import ec.edu.mentora.idn.application.port.in.UserRolesResult;
import ec.edu.mentora.idn.application.port.out.UserRoleStore;
import java.util.UUID;

/** Reads what the institution has assigned. */
public final class ReadUserRoles implements ReadUserRolesUseCase {
  private final UserRoleStore store;

  public ReadUserRoles(UserRoleStore store) {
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
