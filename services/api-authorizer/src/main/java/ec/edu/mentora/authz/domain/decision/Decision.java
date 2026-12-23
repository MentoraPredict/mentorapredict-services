package ec.edu.mentora.authz.domain.decision;

import ec.edu.mentora.authz.domain.token.AccessToken;
import org.jspecify.annotations.Nullable;

/** What happens to one request. */
public sealed interface Decision {

  /** The request reaches the service; the usage key selects the usage plan of the installation. */
  record Allowed(AccessToken token, String usageKey) implements Decision {
    @Override
    public String toString() {
      return "Allowed[token=" + token + "]";
    }
  }

  /** The request stops here. The token is present only when it had already been accepted. */
  record Refused(Reason reason, @Nullable AccessToken token) implements Decision {}

  static Decision allowed(AccessToken token, String usageKey) {
    return new Allowed(token, usageKey);
  }

  static Decision refused(Reason reason, @Nullable AccessToken token) {
    return new Refused(reason, token);
  }
}
