package ec.edu.mentora.tenant.application.port.out;

import java.util.Optional;
import java.util.UUID;

/** Where identity-service announces the identifier of the installation. */
public interface InstallationSourcePort {

  /** The identifier, or empty while identity-service has not published it. */
  Optional<UUID> installationId();
}
