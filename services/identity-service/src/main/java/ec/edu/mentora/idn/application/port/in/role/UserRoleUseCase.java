package ec.edu.mentora.idn.application.port.in.role;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** The roles of the users of an institution: reading them, giving them and taking them. */
public interface UserRoleUseCase {

  /** Reads the roles of one user of an institution. */
  RolesResult read(UUID institutionId, UUID userId);

  /** Gives a base or custom role to a user of the institution. Repeating the request is safe. */
  RolesResult assign(UUID institutionId, UUID userId, String role);

  /**
   * Takes a role from a user and ends the sessions of that user, so no token already issued keeps
   * it. Repeating the request is safe.
   */
  RolesResult remove(UUID institutionId, UUID userId, String role);

  /** The roles of a user after a request, in alphabetical order, or why the request failed. */
  record RolesResult(Status status, List<String> roles) {

    /** The possible outcomes. */
    public enum Status {
      DONE,
      UNKNOWN_ROLE,
      USER_NOT_FOUND
    }

    public RolesResult {
      roles = List.copyOf(roles);
    }

    /** The request was applied and these are the roles of the user. */
    public static RolesResult done(Collection<String> roles) {
      return new RolesResult(Status.DONE, roles.stream().sorted().toList());
    }

    /** An outcome that carries no roles. */
    public static RolesResult of(Status status) {
      return new RolesResult(status, List.of());
    }
  }
}
