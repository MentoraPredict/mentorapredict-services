package ec.edu.mentora.authz.application.port.out;

import ec.edu.mentora.authz.domain.decision.StoredState;
import ec.edu.mentora.authz.domain.token.AccessToken;

/** Reads what Valkey holds about a token. */
public interface AuthorizerStatePort {

  /**
   * Reads every key of one token at once.
   *
   * @throws ec.edu.mentora.authz.domain.decision.RefusalException when Valkey does not answer
   */
  StoredState read(AccessToken token);
}
