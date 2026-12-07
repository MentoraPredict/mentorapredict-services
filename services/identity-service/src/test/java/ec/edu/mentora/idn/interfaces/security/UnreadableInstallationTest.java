package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.emergency.SignInEmergencyAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** While the identifier of the installation cannot be read, nothing is served in its name. */
@ConfiguredApiTest
class UnreadableInstallationTest {
  @Autowired private TestApi api;
  @MockitoBean private ReadInstallationUseCase installation;
  @MockitoBean private ListLoginMethodsUseCase loginMethods;
  @MockitoBean private SignInEmergencyAdministratorUseCase signIn;

  @BeforeEach
  void breakTheStorage() {
    when(installation.institutionId()).thenThrow(new ServiceUnavailableException("down"));
  }

  @Test
  void thePublicRoutesAnswer503() {
    String credentials =
        "{\"username\":\"rector\",\"password\":\"a long enough password\",\"code\":\"123456\"}";

    assertThat(api.call("GET", "/v1/login-methods", "").status()).isEqualTo(503);
    assertThat(api.post("/v1/emergency-sessions", "", Map.of(), credentials).status())
        .isEqualTo(503);
    verifyNoInteractions(loginMethods, signIn);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void noTokenGrantsARole() {
    String token = TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));

    assertThat(api.call("GET", "/v1/permissions", token).status()).isEqualTo(403);
  }
}
