package ec.edu.mentora.idn.application.port.in.installation;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;

/** Tells which institution this installation serves, so no client has to name it. */
public interface ReadInstallationUseCase {

  /**
   * The identifier of the institution of this installation.
   *
   * @throws ServiceUnavailableException when it cannot be read
   */
  UUID institutionId();
}
