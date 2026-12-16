package ec.edu.mentora.idn.application.port.out.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.UUID;

/** Stores the custom roles of each institution without exposing the persistence technology. */
public interface CustomRoleStorePort {
  /**
   * Saves the role with all its permissions, or nothing.
   *
   * @return false when the institution already has a role with that name, ignoring case
   * @throws ServiceUnavailableException when the storage cannot answer
   */
  boolean save(UUID institutionId, CustomRole role);

  /**
   * Returns every custom role of the institution, ordered by name.
   *
   * @throws ServiceUnavailableException when the storage cannot answer
   */
  List<CustomRole> findAll(UUID institutionId);

  /** Replaces the name and the permissions of a role that exists, and announces the change. */
  SaveOutcome replace(UUID institutionId, CustomRole role);

  /** Removes a role nobody holds, and announces it. */
  CustomRoleUseCase.DeleteOutcome delete(UUID institutionId, UUID roleId);

  enum SaveOutcome {
    SAVED,
    NOT_FOUND,
    NAME_TAKEN
  }
}
