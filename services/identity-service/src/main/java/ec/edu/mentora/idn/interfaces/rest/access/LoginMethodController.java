package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.LoginMethodsApi;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethodsResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethod;
import java.util.List;

/**
 * REST adapter of the login screen. Public: the screen asks before anybody is identified. The
 * institution is the one of this installation, and row-level security limits the read to it.
 */
@RestController
public class LoginMethodController implements LoginMethodsApi {
  private final ListLoginMethodsUseCase loginMethods;
  private final ReadInstallationUseCase installation;

  public LoginMethodController(
      ListLoginMethodsUseCase loginMethods, ReadInstallationUseCase installation) {
    this.loginMethods = loginMethods;
    this.installation = installation;
  }

  @Override
  public ResponseEntity<LoginMethodsResponse> getLoginMethods() {
    try {
      UUID institutionId = installation.institutionId();
      TenantContext.set(institutionId);
      return ResponseEntity.ok(LoginMethodMapper.response(loginMethods.execute(institutionId)));
    } finally {
      TenantContext.clear();
    }
  }

  /** Shows the login screen only what it needs of each provider. */
  private static final class LoginMethodMapper {
    private LoginMethodMapper() {}

    static LoginMethodsResponse response(List<AccessProvider> providers) {
      return new LoginMethodsResponse(
          providers.stream()
              .map(
                  provider ->
                      new LoginMethod(
                          provider.id(), AccessProviderMapper.api(provider.kind()), provider.name()))
              .toList());
    }
  }
}
