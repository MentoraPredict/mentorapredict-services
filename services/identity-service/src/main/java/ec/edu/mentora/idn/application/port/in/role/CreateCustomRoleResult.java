package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Outcome of defining a custom role. */
public record CreateCustomRoleResult(
    Status status, @Nullable CustomRole role, List<String> unknownPermissions) {
  public CreateCustomRoleResult {
    unknownPermissions = List.copyOf(unknownPermissions);
  }

  public static CreateCustomRoleResult created(CustomRole role) {
    return new CreateCustomRoleResult(Status.CREATED, role, List.of());
  }

  public static CreateCustomRoleResult unknownPermissions(List<String> codes) {
    return new CreateCustomRoleResult(Status.UNKNOWN_PERMISSIONS, null, List.copyOf(codes));
  }

  public static CreateCustomRoleResult of(Status status) {
    return new CreateCustomRoleResult(status, null, List.of());
  }

  public enum Status {
    CREATED,
    INVALID,
    UNKNOWN_PERMISSIONS,
    NAME_TAKEN,
    UNAVAILABLE
  }
}
