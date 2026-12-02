package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.CustomRole;
import java.util.List;
import java.util.UUID;

/** Stores the custom roles of each institution without exposing the persistence technology. */
public interface CustomRoleStore {
  /**
   * Saves the role with all its permissions, or nothing.
   *
   * @return false when the institution already has a role with that name, ignoring case
   * @throws IllegalStateException when the storage cannot answer
   */
  boolean save(UUID institutionId, CustomRole role);

  /**
   * Returns every custom role of the institution, ordered by name.
   *
   * @throws IllegalStateException when the storage cannot answer
   */
  List<CustomRole> findAll(UUID institutionId);
}
