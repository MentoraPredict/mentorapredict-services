package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Permissions given or denied to one user, apart from their roles. Every method may fail with
 * {@link ServiceUnavailableException}.
 */
public interface UserPermissionUseCase {

  DirectPermissionsResult read(UUID institutionId, UUID userId);

  /** Gives or denies a permission to the user, in place of what was given or denied for it. */
  DirectPermissionsResult put(UUID institutionId, UUID userId, Requested requested);

  DirectPermissionsResult remove(
      UUID institutionId, UUID userId, DirectPermission.Effect effect, String permission);

  /**
   * A permission to give or deny.
   *
   * @param scopes letters of the scopes; a grant names them, and a denial without any takes every
   *     scope the matrix has for the permission
   * @param requestedBy the subject of the token of who asks
   */
  record Requested(
      DirectPermission.Effect effect, String permission, Set<String> scopes, UUID requestedBy) {
    public Requested {
      scopes = Set.copyOf(scopes);
    }
  }

  /** The direct permissions of the user after the request, when it was done. */
  record DirectPermissionsResult(Status status, List<DirectPermission> permissions) {
    public DirectPermissionsResult {
      permissions = List.copyOf(permissions);
    }

    public static DirectPermissionsResult done(List<DirectPermission> permissions) {
      return new DirectPermissionsResult(Status.DONE, permissions);
    }

    public static DirectPermissionsResult of(Status status) {
      return new DirectPermissionsResult(status, List.of());
    }

    /** The outcome of a request about the direct permissions of a user. */
    public enum Status {
      DONE,
      USER_NOT_FOUND,
      /** No role has the permission, or only a base role may hold it and it was to be given. */
      UNKNOWN_PERMISSION,
      /** The matrix does not reach one of the scopes, or a grant names none. */
      INVALID_SCOPE,
      /** Nobody denies a permission to themselves: they could not take it back. */
      OWN_PERMISSION
    }
  }
}
