package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase.RolesResult;
import ec.edu.mentora.idn.interfaces.rest.api.UserRoleAssignmentsApi;
import ec.edu.mentora.idn.interfaces.rest.api.UserRolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.UserRolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter that reads, gives and takes the roles of a user of the institution of the
 * administrator.
 */
@RestController
public class UserRoleController implements UserRolesApi, UserRoleAssignmentsApi {

  private final UserRoleUseCase userRoles;

  public UserRoleController(UserRoleUseCase userRoles) {
    this.userRoles = userRoles;
  }

  @Override
  public ResponseEntity<UserRolesResponse> readUserRoles(UUID userId) {
    return answer(userId, userRoles.read(TenantContext.require(), userId));
  }

  @Override
  public ResponseEntity<UserRolesResponse> assignUserRole(UUID userId, String role) {
    return answer(userId, userRoles.assign(TenantContext.require(), userId, role));
  }

  @Override
  public ResponseEntity<UserRolesResponse> removeUserRole(UUID userId, String role) {
    return answer(userId, userRoles.remove(TenantContext.require(), userId, role));
  }

  /** The answer each outcome of a user role request gets. */
  private static ResponseEntity<UserRolesResponse> answer(UUID userId, RolesResult result) {
    return switch (result.status()) {
      case DONE -> ResponseEntity.ok(new UserRolesResponse(userId, result.roles()));
      case UNKNOWN_ROLE ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The institution has no such role");
      case USER_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    };
  }
}
