package ec.edu.mentora.idn.interfaces.rest.access;

import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.interfaces.rest.api.LoginMethodsApi;
import ec.edu.mentora.idn.interfaces.rest.model.LoginMethodsResponse;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST adapter of the login screen. Public: the screen asks before anybody is identified. The
 * institution comes from the path, and row-level security still limits the read to that
 * institution.
 */
@RestController
public class LoginMethodController implements LoginMethodsApi {
  private final ListLoginMethodsUseCase loginMethods;

  public LoginMethodController(ListLoginMethodsUseCase loginMethods) {
    this.loginMethods = loginMethods;
  }

  @Override
  public ResponseEntity<LoginMethodsResponse> getLoginMethods(UUID institutionId) {
    TenantContext.set(institutionId);
    try {
      return ResponseEntity.ok(LoginMethodMapper.response(loginMethods.execute(institutionId)));
    } catch (IllegalStateException unavailable) {
      throw AccessProviderErrors.unavailable();
    } finally {
      TenantContext.clear();
    }
  }
}
