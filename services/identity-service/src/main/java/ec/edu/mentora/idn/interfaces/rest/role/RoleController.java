package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.idn.interfaces.rest.api.PermissionsApi;
import ec.edu.mentora.idn.interfaces.rest.api.RolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.CreateRoleRequest;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionCatalogueResponse;
import ec.edu.mentora.idn.interfaces.rest.model.Role;
import ec.edu.mentora.idn.interfaces.rest.model.RolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter for the custom roles of the institution of the administrator and for the catalogue
 * of permissions they are made of.
 */
@RestController
public class RoleController implements RolesApi, PermissionsApi {

  private final CustomRoleUseCase roles;

  public RoleController(CustomRoleUseCase roles) {
    this.roles = roles;
  }

  @Override
  public ResponseEntity<Role> createRole(CreateRoleRequest request) {
    CreateResult result =
        roles.create(TenantContext.require(), request.getName(), request.getPermissions());
    return switch (result.status()) {
      case CREATED -> ResponseEntity.status(201).body(role(Objects.requireNonNull(result.role())));
      case INVALID -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      case UNKNOWN_PERMISSIONS -> throw unknownPermissions(result.unknownPermissions());
      case NAME_TAKEN ->
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "The institution has a role with that name");
    };
  }

  @Override
  public ResponseEntity<RolesResponse> listRoles() {
    return ResponseEntity.ok(
        new RolesResponse(
            roles.list(TenantContext.require()).stream().map(RoleController::role).toList()));
  }

  @Override
  public ResponseEntity<PermissionCatalogueResponse> listPermissions() {
    return ResponseEntity.ok(new PermissionCatalogueResponse(PermissionCatalogue.all()));
  }

  private static Role role(CustomRole role) {
    return new Role(
        role.id(), role.name(), role.tokenValue(), List.copyOf(new TreeSet<>(role.permissions())));
  }

  /** A problem detail that names each code that is not in the catalogue. */
  private static ErrorResponseException unknownPermissions(List<String> codes) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.UNPROCESSABLE_CONTENT, "Some permissions are not in the catalogue");
    problem.setProperty("unknownPermissions", codes);
    return new ErrorResponseException(HttpStatus.UNPROCESSABLE_CONTENT, problem, null);
  }
}
