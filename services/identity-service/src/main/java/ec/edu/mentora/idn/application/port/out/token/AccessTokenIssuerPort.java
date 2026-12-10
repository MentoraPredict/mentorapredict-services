package ec.edu.mentora.idn.application.port.out.token;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.IssuedAccessToken;

/** Signs the access tokens of identity-service. */
public interface AccessTokenIssuerPort {
  /**
   * A new token for the grant, valid for a few minutes.
   *
   * @throws ServiceUnavailableException when this installation cannot sign tokens
   */
  IssuedAccessToken issue(AccessGrant grant);
}
