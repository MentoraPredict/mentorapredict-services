package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.ReadUserRolesUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.UserRolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.UserRolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter that reads the roles of a user of the institution of the administrator. */
@RestController
public class UserRoleController implements UserRolesApi {
  private final ReadUserRolesUseCase read;

  public UserRoleController(ReadUserRolesUseCase read) {
    this.read = read;
  }

  @Override
  public ResponseEntity<UserRolesResponse> readUserRoles(UUID userId) {
    return UserRoleAnswers.of(userId, read.execute(TenantContext.require(), userId));
  }
}
