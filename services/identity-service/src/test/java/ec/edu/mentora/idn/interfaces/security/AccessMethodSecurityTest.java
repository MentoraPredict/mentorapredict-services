package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsUseCase;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Who may use the access method administration routes. */
@ConfiguredApiTest
class AccessMethodSecurityTest {
  private static final String BODY =
      """
      {"methods":[
        {"method":"ACTIVE_DIRECTORY","enabled":true},
        {"method":"OWN_ACCOUNTS","enabled":true},
        {"method":"FEDERATION","enabled":false}]}
      """;

  @Autowired private TestApi api;
  @MockitoBean private ReadAccessMethodsUseCase read;
  @MockitoBean private ConfigureAccessMethodsUseCase configure;

  private final UUID institution = UUID.randomUUID();
  private final Map<String, Object> claims = TestAuthority.claims(institution);

  @ParameterizedTest
  @ValueSource(strings = {"AUT", "SEC", "DOC", "EST", "REP", "PLT_ADMIN", "PLT_SUPPORT", "adm"})
  void otherRolesCannotReadOrChangeTheMethods(String role) {
    claims.put("roles", List.of(role));
    String token = TestAuthority.token(claims);

    assertThat(api.call("GET", "/v1/access-methods", token).status()).isEqualTo(403);
    assertThat(api.put("/v1/access-methods", token, Map.of(), BODY).status()).isEqualTo(403);

    verifyNoInteractions(read, configure);
  }

  @Test
  void anAdministratorWithoutAnInstitutionIsForbidden() {
    claims.remove("tid");
    String token = TestAuthority.token(claims);

    assertThat(api.call("GET", "/v1/access-methods", token).status()).isEqualTo(403);
    assertThat(api.put("/v1/access-methods", token, Map.of(), BODY).status()).isEqualTo(403);

    verifyNoInteractions(read, configure);
  }

  @Test
  void theAdministrationRoutesAskForCredentials() {
    assertThat(api.call("GET", "/v1/access-methods", "").status()).isEqualTo(401);
    assertThat(api.put("/v1/access-methods", "", Map.of(), BODY).status()).isEqualTo(401);

    verifyNoInteractions(read, configure);
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "DELETE", "PATCH"})
  void otherMethodsOnTheAdministrationRouteAreDenied(String method) {
    assertThat(api.call(method, "/v1/access-methods", TestAuthority.token(claims)).status())
        .isEqualTo(403);
  }
}
