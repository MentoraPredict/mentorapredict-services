package ec.edu.mentora.idn.interfaces;

import ec.edu.mentora.idn.application.port.in.AssignUserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.RemoveUserRoleUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.UserRoleAssignmentsApi;
import ec.edu.mentora.idn.interfaces.rest.model.UserRolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter that gives and takes roles in the institution of the administrator. */
@RestController
public class UserRoleAssignmentController implements UserRoleAssignmentsApi {
  private final AssignUserRoleUseCase assign;
  private final RemoveUserRoleUseCase remove;

  public UserRoleAssignmentController(AssignUserRoleUseCase assign, RemoveUserRoleUseCase remove) {
    this.assign = assign;
    this.remove = remove;
  }

  @Override
  public ResponseEntity<UserRolesResponse> assignUserRole(UUID userId, String role) {
    return UserRoleAnswers.of(userId, assign.execute(TenantContext.require(), userId, role));
  }

  @Override
  public ResponseEntity<UserRolesResponse> removeUserRole(UUID userId, String role) {
    return UserRoleAnswers.of(userId, remove.execute(TenantContext.require(), userId, role));
  }
}
