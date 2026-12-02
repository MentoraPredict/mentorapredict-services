package ec.edu.mentora.idn.interfaces.security;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.access.ListLoginMethodsUseCase;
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

/** The public route the login screen uses to learn how an institution lets people in. */
@ConfiguredApiTest
class LoginMethodRoutesTest {
  @Autowired private TestApi api;
  @MockitoBean private ListLoginMethodsUseCase loginMethods;

  private final UUID institution = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @Test
  void theLoginScreenReadsTheMethodsWithoutAToken() {
    UUID chosen = UUID.randomUUID();
    UUID provider = UUID.randomUUID();
    when(loginMethods.execute(chosen))
        .thenReturn(List.of(new AccessProvider(provider, OIDC, "Google", true)));

    TestApi.Reply reply =
        api.call("GET", "/v1/institutions/" + chosen + "/login-methods?tid=" + institution, "");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body())
        .isEqualTo(
            "{\"methods\":[{\"id\":\"" + provider + "\",\"kind\":\"OIDC\",\"name\":\"Google\"}]}");
    verify(loginMethods).execute(chosen);
    assertThat(TenantContext.current()).isEmpty();
  }

  @Test
  void theLoginScreenDoesNotNeedAnAdministratorEvenWithAnotherRole() {
    claims.put("roles", List.of("EST"));
    when(loginMethods.execute(institution)).thenReturn(List.of());

    TestApi.Reply reply =
        api.call(
            "GET",
            "/v1/institutions/" + institution + "/login-methods",
            TestAuthority.token(claims));

    assertThat(reply.status()).isEqualTo(200);
  }

  @Test
  void theLoginScreenAnswers503WhenTheStorageIsDown() {
    UUID chosen = UUID.randomUUID();
    when(loginMethods.execute(chosen)).thenThrow(new IllegalStateException());

    assertThat(api.call("GET", "/v1/institutions/" + chosen + "/login-methods", "").status())
        .isEqualTo(503);
    assertThat(TenantContext.current()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"not-a-uuid", "1", "00000000-0000-0000-0000"})
  void theLoginScreenRejectsAnInstitutionThatIsNotAnIdentifier(String id) {
    assertThat(api.call("GET", "/v1/institutions/" + id + "/login-methods", "").status())
        .isEqualTo(400);

    verifyNoInteractions(loginMethods);
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "PUT", "DELETE"})
  void theLoginRouteIsOnlyReadable(String method) {
    String path = "/v1/institutions/" + institution + "/login-methods";

    assertThat(api.call(method, path, "").status()).isEqualTo(401);
    assertThat(api.call(method, path, TestAuthority.token(claims)).status()).isEqualTo(403);
  }
}
