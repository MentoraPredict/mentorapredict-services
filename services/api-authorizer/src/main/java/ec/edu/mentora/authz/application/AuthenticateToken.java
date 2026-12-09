package ec.edu.mentora.authz.application;

import ec.edu.mentora.authz.application.port.out.TokenSignaturePort;
import ec.edu.mentora.authz.domain.token.AccessToken;
import ec.edu.mentora.authz.domain.token.BearerToken;
import ec.edu.mentora.authz.domain.token.TokenRules;
import java.time.Clock;
import org.jspecify.annotations.Nullable;

/** Applies the token checks of the contract: header, signature and claims. */
public final class AuthenticateToken {
  private final TokenSignaturePort signatures;
  private final Clock clock;

  public AuthenticateToken(TokenSignaturePort signatures, Clock clock) {
    this.signatures = signatures;
    this.clock = clock;
  }

  AccessToken authenticate(@Nullable String authorizationHeader) {
    var signed = signatures.verify(BearerToken.from(authorizationHeader));
    return TokenRules.accept(signed, clock.instant());
  }
}
