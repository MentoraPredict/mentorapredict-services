package ec.edu.mentora.idn.interfaces.rest.role;

import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.DirectPermissionsResult;
import ec.edu.mentora.idn.application.port.in.role.UserPermissionUseCase.Requested;
import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase;
import ec.edu.mentora.idn.application.port.in.role.UserRoleUseCase.RolesResult;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import ec.edu.mentora.idn.interfaces.rest.api.UserPermissionsApi;
import ec.edu.mentora.idn.interfaces.rest.api.UserRoleAssignmentsApi;
import ec.edu.mentora.idn.interfaces.rest.api.UserRolesApi;
import ec.edu.mentora.idn.interfaces.rest.model.DirectPermissionsResponse;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionGrant;
import ec.edu.mentora.idn.interfaces.rest.model.PermissionScopesRequest;
import ec.edu.mentora.idn.interfaces.rest.model.UserRolesResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST adapter of the roles and direct permissions of a user of the institution of the
 * administrator.
 */
@RestController
public class UserRoleController
    implements UserRolesApi, UserRoleAssignmentsApi, UserPermissionsApi {

  private final UserRoleUseCase userRoles;
  private final UserPermissionUseCase userPermissions;

  private final SignedInUser user;

  public UserRoleController(
      UserRoleUseCase userRoles, UserPermissionUseCase userPermissions, SignedInUser user) {
    this.userRoles = userRoles;
    this.userPermissions = userPermissions;
    this.user = user;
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

  @Override
  public ResponseEntity<DirectPermissionsResponse> readUserPermissions(UUID userId) {
    return answer(userId, userPermissions.read(TenantContext.require(), userId));
  }

  @Override
  public ResponseEntity<DirectPermissionsResponse> putUserPermissionGrant(
      UUID userId, String permission, PermissionScopesRequest request) {
    return put(userId, Effect.GRANT, permission, request);
  }

  @Override
  public ResponseEntity<DirectPermissionsResponse> removeUserPermissionGrant(
      UUID userId, String permission) {
    return remove(userId, Effect.GRANT, permission);
  }

  @Override
  public ResponseEntity<DirectPermissionsResponse> putUserPermissionDenial(
      UUID userId, String permission, PermissionScopesRequest request) {
    return put(userId, Effect.DENY, permission, request);
  }

  @Override
  public ResponseEntity<DirectPermissionsResponse> removeUserPermissionDenial(
      UUID userId, String permission) {
    return remove(userId, Effect.DENY, permission);
  }

  private ResponseEntity<DirectPermissionsResponse> put(
      UUID userId, Effect effect, String permission, PermissionScopesRequest request) {
    return answer(
        userId,
        userPermissions.put(
            TenantContext.require(),
            userId,
            new Requested(
                effect,
                permission,
                new HashSet<>(Objects.requireNonNullElse(request.getScopes(), List.of())),
                user.id())));
  }

  private ResponseEntity<DirectPermissionsResponse> remove(
      UUID userId, Effect effect, String permission) {
    return answer(
        userId, userPermissions.remove(TenantContext.require(), userId, effect, permission));
  }

  /** The answer each outcome of a direct permission request gets. */
  private static ResponseEntity<DirectPermissionsResponse> answer(
      UUID userId, DirectPermissionsResult result) {
    return switch (result.status()) {
      case DONE ->
          ResponseEntity.ok(
              new DirectPermissionsResponse(
                  userId,
                  listed(result.permissions(), Effect.GRANT),
                  listed(result.permissions(), Effect.DENY)));
      case UNKNOWN_PERMISSION ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The permission cannot be set for a user");
      case INVALID_SCOPE ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "The scopes are not valid for the permission");
      case OWN_PERMISSION ->
          throw new ResponseStatusException(
              HttpStatus.UNPROCESSABLE_CONTENT, "Nobody denies a permission to themselves");
      case USER_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    };
  }

  /** Those of one effect, in alphabetical order of permission, with what each covers today. */
  private static List<PermissionGrant> listed(List<DirectPermission> permissions, Effect effect) {
    return permissions.stream()
        .filter(one -> one.effect() == effect && !one.reach().isEmpty())
        .sorted((first, second) -> first.permission().compareTo(second.permission()))
        .map(one -> RoleController.grant(new Grant(one.permission(), one.reach())))
        .toList();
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
