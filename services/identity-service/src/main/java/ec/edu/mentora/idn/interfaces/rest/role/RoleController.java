package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleResult;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.ListCustomRolesUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.RolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.CreateRoleRequest;
import ec.edu.mentora.idn.interfaces.rest.model.Role;
import ec.edu.mentora.idn.interfaces.rest.model.RolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** REST adapter for the custom roles of the institution of the administrator. */
@RestController
public class RoleController implements RolesApi {
  private final CreateCustomRoleUseCase create;
  private final ListCustomRolesUseCase list;

  public RoleController(CreateCustomRoleUseCase create, ListCustomRolesUseCase list) {
    this.create = create;
    this.list = list;
  }

  @Override
  public ResponseEntity<Role> createRole(CreateRoleRequest request) {
    CreateCustomRoleResult result =
        create.execute(TenantContext.require(), request.getName(), request.getPermissions());
    return switch (result.status()) {
      case CREATED ->
          ResponseEntity.status(201)
              .body(RoleResponses.role(Objects.requireNonNull(result.role())));
      case INVALID -> throw RoleResponses.badRequest();
      case UNKNOWN_PERMISSIONS ->
          throw RoleResponses.unknownPermissions(result.unknownPermissions());
      case NAME_TAKEN -> throw RoleResponses.nameTaken();
      case UNAVAILABLE -> throw RoleResponses.unavailable();
    };
  }

  @Override
  public ResponseEntity<RolesResponse> listRoles() {
    try {
      return ResponseEntity.ok(RoleResponses.roles(list.execute(TenantContext.require())));
    } catch (IllegalStateException unavailable) {
      throw RoleResponses.unavailable();
    }
  }
}
