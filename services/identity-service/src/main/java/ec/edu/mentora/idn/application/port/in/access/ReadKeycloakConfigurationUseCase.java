package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import java.util.Optional;
import java.util.UUID;

/** The configuration an administrator saved, without its secret. */
public interface ReadKeycloakConfigurationUseCase {
  Optional<KeycloakConnection> execute(UUID institutionId);
}
