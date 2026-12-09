package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.KeycloakCredentials;
import java.util.UUID;

/** Replaces the Keycloak configuration once it is verified. */
public interface SaveKeycloakConfigurationUseCase {
  /**
   * Verifies the proposal and stores it.
   *
   * @param confirmed whether the administrator accepts that some accounts stop working
   * @param authorId the administrator, kept in the history
   */
  KeycloakChangeResult execute(
      UUID institutionId, KeycloakCredentials proposed, boolean confirmed, UUID authorId);
}
