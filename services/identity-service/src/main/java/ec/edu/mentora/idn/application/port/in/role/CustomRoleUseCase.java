package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The custom roles of an institution: defining them and listing them. */
public interface CustomRoleUseCase {

  /** Defines a role of an institution from permissions of the catalogue. */
  CreateResult create(UUID institutionId, String name, Collection<String> permissions);

  /**
   * Returns every custom role of the institution, ordered by name.
   *
   * @throws ServiceUnavailableException when the roles cannot be read
   */
  List<CustomRole> list(UUID institutionId);

  /** Changes the name and the permissions of a role; whoever holds it sees the change. */
  CreateResult update(UUID institutionId, UUID roleId, String name, Collection<String> permissions);

  /** A role somebody holds is not deleted: it has to be taken from them first. */
  DeleteOutcome delete(UUID institutionId, UUID roleId);

  enum DeleteOutcome {
    DELETED,
    NOT_FOUND,
    IN_USE
  }

  /** Outcome of defining a custom role. */
  record CreateResult(Status status, @Nullable CustomRole role, List<String> unknownPermissions) {

    public CreateResult {
      unknownPermissions = List.copyOf(unknownPermissions);
    }

    public static CreateResult created(CustomRole role) {
      return new CreateResult(Status.CREATED, role, List.of());
    }

    public static CreateResult updated(CustomRole role) {
      return new CreateResult(Status.UPDATED, role, List.of());
    }

    public static CreateResult unknownPermissions(List<String> codes) {
      return new CreateResult(Status.UNKNOWN_PERMISSIONS, null, List.copyOf(codes));
    }

    public static CreateResult of(Status status) {
      return new CreateResult(status, null, List.of());
    }

    /** The possible outcomes. */
    public enum Status {
      CREATED,
      UPDATED,
      INVALID,
      UNKNOWN_PERMISSIONS,
      NAME_TAKEN,
      NOT_FOUND
    }
  }
}
