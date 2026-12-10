package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;
import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.util.Optional;
import java.util.UUID;

/** What an administrator does with the Keycloak of the institution: read, try, save and restore. */
public interface KeycloakConfigurationUseCase {

  /** The configuration an administrator saved, without its secret. */
  Optional<KeycloakConnection> read(UUID institutionId);

  /** Tries a proposal without saving it. An empty secret stands for the stored one. */
  ChangeResult test(UUID institutionId, KeycloakCredentials proposed);

  /**
   * Verifies the proposal and stores it, replacing the configuration.
   *
   * @param confirmed whether the administrator accepts that some accounts stop working
   * @param authorId the administrator, kept in the history
   */
  ChangeResult save(
      UUID institutionId, KeycloakCredentials proposed, boolean confirmed, UUID authorId);

  /**
   * Goes back to the Keycloak the installation was started with, removing what was saved.
   *
   * @param confirmed whether the administrator accepts that some accounts stop working
   * @param authorId the administrator, kept in the history
   */
  ChangeResult restore(UUID institutionId, boolean confirmed, UUID authorId);

  /** What happened to a requested change of the Keycloak configuration. */
  sealed interface ChangeResult {

    /** The change was accepted. */
    record Accepted() implements ChangeResult {}

    /** The proposal cannot be used. */
    record Refused(KeycloakProblem problem) implements ChangeResult {}

    /** Nothing changed: that many users could no longer sign in with Keycloak unless confirmed. */
    record ConfirmationNeeded(int accountsThatStopWorking) implements ChangeResult {}
  }
}
