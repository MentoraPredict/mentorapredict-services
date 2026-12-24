package ec.edu.mentora.idn.application.port.out.authorizationstate;

import java.util.UUID;

/** Whether the institution is suspended, as tenant-service publishes it. */
public interface InstitutionStatePort {

  /**
   * Whether its people must not receive tokens.
   *
   * @throws ec.edu.mentora.idn.application.ServiceUnavailableException when it cannot be known
   */
  boolean suspended(UUID institutionId);
}
