package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.RedirectReturn;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort;
import ec.edu.mentora.idn.application.port.out.provider.RedirectStart;
import ec.edu.mentora.idn.application.port.out.provider.SignInOutcome;
import ec.edu.mentora.idn.application.port.out.provider.SignInRequest;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderRef;
import org.springframework.stereotype.Component;

/** Signs in on the page of Keycloak with the authorization code flow and PKCE. */
@Component
final class KeycloakRedirectSignIn implements RedirectSignInPort {
  private final KeycloakAuthorization authorization;

  KeycloakRedirectSignIn(KeycloakAuthorization authorization) {
    this.authorization = authorization;
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public RedirectStart start(ProviderRef provider, SignInRequest request) {
    return new RedirectStart(authorization.page(request.returnTo(), request.state()));
  }

  @Override
  public SignInOutcome complete(ProviderRef provider, RedirectReturn answer) {
    String code = answer.parameters().get("code");
    return code == null
        ? new SignInOutcome.Rejected()
        : authorization.confirm(code, answer.state());
  }
}
