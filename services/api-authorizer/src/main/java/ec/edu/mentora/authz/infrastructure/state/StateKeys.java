package ec.edu.mentora.authz.infrastructure.state;

import ec.edu.mentora.authz.domain.token.AccessToken;
import java.util.UUID;

/** The keys of the authorizer contract, in the order of the stored state. */
final class StateKeys {
  private static final String PREFIX = "mp:authz:v1:";

  private StateKeys() {}

  static String[] of(AccessToken token) {
    UUID institution = token.institutionId();
    return new String[] {
      PREFIX + "revocations:ready",
      PREFIX + "installation",
      PREFIX + "revoked:user:" + institution + ":" + token.subject(),
      PREFIX + "revoked:session:" + institution + ":" + token.sessionId(),
      PREFIX + "institution:" + institution
    };
  }
}
