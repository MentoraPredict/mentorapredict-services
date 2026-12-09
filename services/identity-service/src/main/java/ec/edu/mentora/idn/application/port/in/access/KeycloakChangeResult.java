package ec.edu.mentora.idn.application.port.in.access;

import ec.edu.mentora.idn.domain.access.KeycloakProblem;

/** What happened to a requested change of the Keycloak configuration. */
public sealed interface KeycloakChangeResult {
  /** The change was accepted. */
  record Accepted() implements KeycloakChangeResult {}

  record Refused(KeycloakProblem problem) implements KeycloakChangeResult {}

  /** Nothing changed: that many users could no longer sign in with Keycloak unless confirmed. */
  record ConfirmationNeeded(int accountsThatStopWorking) implements KeycloakChangeResult {}
}
