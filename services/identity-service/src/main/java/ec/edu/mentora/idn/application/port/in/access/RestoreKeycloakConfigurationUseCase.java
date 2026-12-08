package ec.edu.mentora.idn.application.port.in.access;

import java.util.UUID;

/** Goes back to the Keycloak the installation was started with. */
public interface RestoreKeycloakConfigurationUseCase {
  /**
   * Removes what the administrator saved.
   *
   * @param confirmed whether the administrator accepts that some accounts stop working
   * @param authorId the administrator, kept in the history
   */
  KeycloakChangeResult execute(UUID institutionId, boolean confirmed, UUID authorId);
}
