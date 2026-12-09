package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import java.util.UUID;

/** Tries a proposed configuration without saving it. */
public interface TestKeycloakConfigurationUseCase {
  /** An empty secret stands for the stored one, only while the address stays the same. */
  KeycloakChangeResult execute(UUID institutionId, KeycloakCredentials proposed);
}
