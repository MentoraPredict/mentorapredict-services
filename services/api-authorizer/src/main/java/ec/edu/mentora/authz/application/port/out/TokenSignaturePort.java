package ec.edu.mentora.authz.application.port.out;

import ec.edu.mentora.authz.domain.token.SignedClaims;

/** Verifies the signature of a token with the keys of a trusted issuer. */
public interface TokenSignaturePort {

  /**
   * Returns the claims of a token signed by the issuer it names.
   *
   * @throws ec.edu.mentora.authz.domain.decision.RefusalException when the token cannot be read or
   *     trusted, or the keys of its issuer cannot be obtained
   */
  SignedClaims verify(String token);
}
