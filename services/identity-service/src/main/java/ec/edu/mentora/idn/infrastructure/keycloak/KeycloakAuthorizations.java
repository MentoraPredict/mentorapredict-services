package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The authorization code flow against the Keycloak an institution uses at this moment. */
@Component
final class KeycloakAuthorizations {
  private final KeycloakConnections connections;
  private final RedirectSignInSettings redirects;
  private final KeycloakIdTokenCache idTokens;

  KeycloakAuthorizations(
      KeycloakConnections connections,
      RedirectSignInSettings redirects,
      KeycloakIdTokenCache idTokens) {
    this.connections = connections;
    this.redirects = redirects;
    this.idTokens = idTokens;
  }

  KeycloakAuthorization of(UUID institutionId) {
    var keycloak = connections.of(institutionId);
    return new KeycloakAuthorization(
        keycloak.settings(), keycloak.address(), redirects, idTokens.of(keycloak));
  }
}
