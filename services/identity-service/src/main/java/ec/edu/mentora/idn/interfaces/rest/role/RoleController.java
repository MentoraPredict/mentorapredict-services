package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.CreateResult;
import ec.edu.mentora.idn.application.port.in.role.EffectivePermissionsUseCase;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.PermissionsApi;
import ec.edu.mentora.idn.interfaces.rest.api.RolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.CreateRoleRequest;
import ec.edu.mentora.idn.interfaces.rest.model.EffectivePermissionsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionCatalogueResponse;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionGrant;
import ec.edu.mentora.idn.interfaces.rest.model.Role;
import ec.edu.mentora.idn.interfaces.rest.model.RolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter for the custom roles of the institution of the administrator, for the catalogue of
 * permissions they are made of and for the effective permissions of whoever asks.
 */
@RestController
public class RoleController implements RolesApi, PermissionsApi {

  private final CustomRoleUseCase roles;
  private final EffectivePermissionsUseCase permissions;
  private final SignedInUser user;

  public RoleController(
      CustomRoleUseCase roles, EffectivePermissionsUseCase permissions, SignedInUser user) {
    this.roles = roles;
    this.permissions = permissions;
    this.user = user;
  }

  @Override
  public ResponseEntity<Role> createRole(CreateRoleRequest request) {
    return saved(
        roles.create(TenantContext.require(), request.getName(), request.getPermissions()));
  }

  @Override
  public ResponseEntity<Role> updateRole(UUID roleId, CreateRoleRequest request) {
    return saved(
        roles.update(TenantContext.require(), roleId, request.getName(), request.getPermissions()));
  }

  @Override
  public ResponseEntity<Void> deleteRole(UUID roleId) {
    return switch (roles.delete(TenantContext.require(), roleId)) {
      case DELETED -> ResponseEntity.noContent().build();
      case NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
      case IN_USE ->
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "Some users hold the role; take it from them first");
    };
  }

  private static ResponseEntity<Role> saved(CreateResult result) {
    return switch (result.status()) {
      case CREATED -> ResponseEntity.status(201).body(role(Objects.requireNonNull(result.role())));
      case UPDATED -> ResponseEntity.ok(role(Objects.requireNonNull(result.role())));
      case INVALID -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
      case UNKNOWN_PERMISSIONS -> throw unknownPermissions(result.unknownPermissions());
      case NAME_TAKEN ->
          throw new ResponseStatusException(
              HttpStatus.CONFLICT, "The institution has a role with that name");
      case NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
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

  /** Only answers about the user of the token: no parameter names another one. */
  @Override
  public ResponseEntity<EffectivePermissionsResponse> readMyPermissions() {
    EffectivePermissions effective =
        user.signedByThisService()
            ? permissions.read(user.institutionId(), user.id())
            : permissions.readForAccount(user.institutionId(), user.id());
    return ResponseEntity.ok(
        new EffectivePermissionsResponse(
            effective.version(),
            effective.grants().stream().map(RoleController::grant).toList(),
            effective.denials().stream().map(RoleController::grant).toList()));
  }

  static PermissionGrant grant(Grant grant) {
    return new PermissionGrant(
        grant.permission(),
        grant.scopes().stream().map(scope -> String.valueOf(scope.code())).toList());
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
