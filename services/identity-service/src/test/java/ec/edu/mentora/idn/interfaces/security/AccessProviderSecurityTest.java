package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderUseCase;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Who may use the access provider administration routes. */
@ConfiguredApiTest
class AccessProviderSecurityTest {
  private static final String ROUTE = "/v1/access-providers";
  private static final String ARRANGE =
      "{\"providers\":[{\"id\":\"00000000-0000-0000-0000-000000000001\",\"enabled\":true}]}";
  private static final String ADD = "{\"kind\":\"OIDC\",\"name\":\"Google\"}";

  @Autowired private TestApi api;
  @MockitoBean private ReadAccessProvidersUseCase read;
  @MockitoBean private ConfigureAccessProvidersUseCase configure;
  @MockitoBean private AddAccessProviderUseCase add;

  private final Map<String, Object> claims = TestAuthority.claims(UUID.randomUUID());

  @ParameterizedTest
  @ValueSource(strings = {"AUT", "SEC", "DOC", "EST", "REP", "PLT_ADMIN", "PLT_SUPPORT", "adm"})
  void otherRolesCannotReadOrChangeTheProviders(String role) {
    claims.put("roles", List.of(role));

    assertEveryRouteAnswers(TestAuthority.token(claims), 403);
  }

  @Test
  void anAdministratorWithoutAnInstitutionIsForbidden() {
    claims.remove("tid");

    assertEveryRouteAnswers(TestAuthority.token(claims), 403);
  }

  @Test
  void theAdministrationRoutesAskForCredentials() {
    assertEveryRouteAnswers("", 401);
  }

  @ParameterizedTest
  @ValueSource(strings = {"DELETE", "PATCH"})
  void otherMethodsOnTheAdministrationRouteAreDenied(String method) {
    assertThat(api.call(method, ROUTE, TestAuthority.token(claims)).status()).isEqualTo(403);
  }

  private void assertEveryRouteAnswers(String token, int status) {
    assertThat(api.call("GET", ROUTE, token).status()).isEqualTo(status);
    assertThat(api.put(ROUTE, token, Map.of(), ARRANGE).status()).isEqualTo(status);
    assertThat(api.post(ROUTE, token, Map.of(), ADD).status()).isEqualTo(status);
    verifyNoInteractions(read, configure, add);
  }
}
