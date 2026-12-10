package ec.edu.mentora.idn.interfaces.security;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The public route the login screen uses to learn how the institution lets people in. */
@ConfiguredApiTest
class LoginMethodRoutesTest {
  private static final String ROUTE = "/v1/login-methods";

  @Autowired private TestApi api;
  @MockitoBean private AccessProviderUseCase loginMethods;

  private final UUID institution = TestInstallation.INSTITUTION;

  @Test
  void theLoginScreenReadsTheMethodsWithoutATokenOrAnInstitution() {
    UUID provider = UUID.randomUUID();
    when(loginMethods.loginMethods(institution))
        .thenReturn(List.of(new AccessProvider(provider, OIDC, "Google", true)));

    TestApi.Reply reply = api.call("GET", ROUTE + "?tid=" + UUID.randomUUID(), "");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .isEqualTo(
            "{\"methods\":[{\"id\":\"" + provider + "\",\"kind\":\"OIDC\",\"name\":\"Google\"}]}");
    verify(loginMethods).loginMethods(institution);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void aTokenOfAnotherInstitutionDoesNotChangeWhatIsRead() {
    Map<String, Object> claims = TestAuthority.claims(UUID.randomUUID());
    when(loginMethods.loginMethods(institution)).thenReturn(List.of());

    TestApi.Reply reply = api.call("GET", ROUTE, TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
    verify(loginMethods).loginMethods(institution);
  }

  @Test
  void theLoginScreenAnswers503WhenTheStorageIsDown() {
    when(loginMethods.loginMethods(institution)).thenThrow(new ServiceUnavailableException("down"));

    assertThat(api.call("GET", ROUTE, "").status()).isEqualTo(503);
    assertThat(TenantContext.current()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "PUT", "DELETE"})
  void theLoginRouteIsOnlyReadable(String method) {
    String token = TestAuthority.token(TestAuthority.claims(institution));

    assertThat(api.call(method, ROUTE, "").status()).isEqualTo(401);
    assertThat(api.call(method, ROUTE, token).status()).isEqualTo(403);
  }
}
