package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.role.EffectivePermissions;
import java.util.UUID;

/** What a member of an institution may do, from the roles identity-service keeps for them. */
public interface EffectivePermissionsUseCase {

  /**
   * Returns the effective permissions of one member of the institution.
   *
   * @throws ServiceUnavailableException when the roles cannot be read
   */
  EffectivePermissions read(UUID institutionId, UUID userId);
}
