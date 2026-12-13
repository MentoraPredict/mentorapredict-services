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

  /**
   * The same for a token of Keycloak, whose subject names the account and not the user. An account
   * linked to no user only has what every member has.
   *
   * @throws ServiceUnavailableException when the link or the roles cannot be read
   */
  EffectivePermissions readForAccount(UUID institutionId, UUID accountId);
}
