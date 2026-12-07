package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import ec.edu.mentora.idn.application.port.in.account.CreateAccountUseCase;
import ec.edu.mentora.idn.application.port.in.role.CreateCustomRoleUseCase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** An installation serves one institution: the others get nothing, and no route names one. */
@ConfiguredApiTest
class InstallationRoutesTest {
  @Autowired private TestApi api;
  @MockitoBean private CreateAccountUseCase accounts;
  @MockitoBean private CreateCustomRoleUseCase roles;

  private final String foreign = TestAuthority.token(TestAuthority.claims(UUID.randomUUID()));

  @Test
  void noAccountIsCreatedForAnotherInstitution() {
    String request = "{\"personId\":\"%s\",\"email\":\"person@example.com\"}";

    TestApi.Reply reply =
        api.post("/v1/accounts", foreign, Map.of(), request.formatted(UUID.randomUUID()));

    assertThat(reply.status()).isEqualTo(403);
    verifyNoInteractions(accounts);
  }

  @Test
  void noRoleIsDefinedForAnotherInstitution() {
    String request = "{\"name\":\"Coordinator\",\"permissions\":[\"grd.grade.read\"]}";

    assertThat(api.post("/v1/roles", foreign, Map.of(), request).status()).isEqualTo(403);
    verifyNoInteractions(roles);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v1/permissions", "/v1/roles", "/v1/access-providers"})
  void anAdministratorOfAnotherInstitutionReadsNothing(String route) {
    assertThat(api.call("GET", route, foreign).status()).isEqualTo(403);
  }

  @ParameterizedTest
  @CsvSource({
    "GET, login-methods",
    "POST, emergency-sessions",
    "POST, emergency-activations",
    "POST, emergency-activations/confirmation"
  })
  void theRoutesThatNamedTheInstitutionAreGone(String method, String route) {
    String path = "/v1/institutions/" + TestInstallation.INSTITUTION + "/" + route;
    String own = TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));

    assertThat(api.call(method, path, "").status()).isEqualTo(401);
    assertThat(api.call(method, path, own).status()).isEqualTo(403);
  }
}
