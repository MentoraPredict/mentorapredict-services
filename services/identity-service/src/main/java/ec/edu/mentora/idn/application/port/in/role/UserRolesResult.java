package ec.edu.mentora.idn.application.port.in.role;

import java.util.Collection;
import java.util.List;

/** The roles of a user after a request, in alphabetical order, or why the request failed. */
public record UserRolesResult(Status status, List<String> roles) {

  /** The possible outcomes. */
  public enum Status {
    DONE,
    UNKNOWN_ROLE,
    USER_NOT_FOUND,
    UNAVAILABLE
  }

  public UserRolesResult {
    roles = List.copyOf(roles);
  }

  /** The request was applied and these are the roles of the user. */
  public static UserRolesResult done(Collection<String> roles) {
    return new UserRolesResult(Status.DONE, roles.stream().sorted().toList());
  }

  /** An outcome that carries no roles. */
  public static UserRolesResult of(Status status) {
    return new UserRolesResult(status, List.of());
  }
}
