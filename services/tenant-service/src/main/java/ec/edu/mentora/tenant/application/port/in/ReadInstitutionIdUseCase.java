package ec.edu.mentora.tenant.application.port.in;

import java.util.UUID;

/** The identifier of the institution of this installation. */
public interface ReadInstitutionIdUseCase {

  /**
   * The identifier, which never changes once known.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException while the institution is
   *     not installed
   */
  UUID institutionId();
}
