package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.session.RedirectSignInSettings;
import java.net.URI;
import java.util.Set;

/** Test support: the checks as the application assembles them. */
final class KeycloakChecks {
  private KeycloakChecks() {}

  static KeycloakConnectionCheck check(String listed, String callback) {
    return new KeycloakConnectionCheck(
        new KeycloakAddressPolicy(listed),
        new KeycloakRealmProbe(),
        new KeycloakServiceAccountProbe(),
        new KeycloakCallbackProbe(new RedirectSignInSettings(URI.create(callback), Set.of())));
  }
}
