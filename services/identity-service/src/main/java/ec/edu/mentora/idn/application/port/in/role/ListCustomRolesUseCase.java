package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.List;
import java.util.UUID;

/** Lists the custom roles of an institution. */
public interface ListCustomRolesUseCase {
  /**
   * Returns every custom role of the institution, ordered by name.
   *
   * @throws ServiceUnavailableException when the roles cannot be read
   */
  List<CustomRole> execute(UUID institutionId);
}
