package ec.edu.mentora.authz.application;

import ec.edu.mentora.authz.application.port.in.AuthorizeRequestUseCase;
import ec.edu.mentora.authz.application.port.out.AuthorizerStatePort;
import ec.edu.mentora.authz.application.port.out.UsageKeyPort;
import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import ec.edu.mentora.authz.domain.token.AccessToken;
import org.jspecify.annotations.Nullable;

/** Checks the token first and then, only for an accepted one, the state kept in Valkey. */
public final class AuthorizeRequest implements AuthorizeRequestUseCase {
  private final AuthenticateToken authentication;
  private final AuthorizerStatePort state;
  private final UsageKeyPort usage;

  public AuthorizeRequest(
      AuthenticateToken authentication, AuthorizerStatePort state, UsageKeyPort usage) {
    this.authentication = authentication;
    this.state = state;
    this.usage = usage;
  }

  @Override
  public Decision authorize(@Nullable String authorizationHeader) {
    AccessToken token;
    try {
      token = authentication.authenticate(authorizationHeader);
    } catch (RefusalException refused) {
      return Decision.refused(refused.reason(), null);
    }
    try {
      return decide(token);
    } catch (RefusalException refused) {
      return Decision.refused(refused.reason(), token);
    }
  }

  private Decision decide(AccessToken token) {
    var refusal = state.read(token).refusalOf(token);
    if (refusal.isPresent()) {
      return Decision.refused(refusal.get(), token);
    }
    var key = usage.usageKey();
    return key.isPresent()
        ? Decision.allowed(token, key.get())
        : Decision.refused(Reason.NOT_CONFIGURED, token);
  }
}
