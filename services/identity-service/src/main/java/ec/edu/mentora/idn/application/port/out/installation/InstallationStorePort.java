package ec.edu.mentora.idn.application.port.out.installation;

import java.util.UUID;

/** The stored identifier of the institution this installation serves. */
public interface InstallationStorePort {

  /**
   * The identifier generated when the database was created. It never changes.
   *
   * @throws IllegalStateException when it cannot be read
   */
  UUID institutionId();
}
