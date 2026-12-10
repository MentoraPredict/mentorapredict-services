package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectReturn;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectStart;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectStartRequest;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import org.springframework.stereotype.Component;

/** Signs in on the page of Keycloak with the authorization code flow and PKCE. */
@Component
final class KeycloakRedirectSignIn implements RedirectSignInPort {
  private final KeycloakAuthorizations authorizations;

  KeycloakRedirectSignIn(KeycloakAuthorizations authorizations) {
    this.authorizations = authorizations;
  }

  @Override
  public ProviderKind kind() {
    return ProviderKind.KEYCLOAK;
  }

  @Override
  public RedirectStart start(ProviderRef provider, RedirectStartRequest request) {
    return new RedirectStart(
        authorizations.of(provider.institutionId()).page(request.returnTo(), request.state()));
  }

  @Override
  public SignInOutcome complete(ProviderRef provider, RedirectReturn answer) {
    String code = answer.parameters().get("code");
    return code == null
        ? new SignInOutcome.Rejected()
        : authorizations.of(provider.institutionId()).confirm(code, answer.state());
  }
}
