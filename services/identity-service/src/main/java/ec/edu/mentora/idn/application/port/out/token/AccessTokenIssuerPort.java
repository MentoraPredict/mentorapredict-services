package ec.edu.mentora.idn.application.port.out.token;

import ec.edu.mentora.idn.domain.token.AccessGrant;

/** Signs the access tokens of identity-service. */
public interface AccessTokenIssuerPort {
  /**
   * A new token for the grant, valid for a few minutes.
   *
   * @throws IllegalStateException when this installation cannot sign tokens
   */
  IssuedAccessToken issue(AccessGrant grant);
}
