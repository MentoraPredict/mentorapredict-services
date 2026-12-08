package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.LinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.application.port.in.account.UnlinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.domain.account.LinkOutcome;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ConfiguredApiTest
class KeycloakAccountRoutesTest {
  private static final String PATH = "/v1/users/" + UUID.randomUUID() + "/keycloak-account";
  private static final String BODY = "{\"subject\":\"" + UUID.randomUUID() + "\"}";

  @Autowired private TestApi api;
  @MockitoBean private LinkKeycloakAccountUseCase link;
  @MockitoBean private UnlinkKeycloakAccountUseCase unlink;

  @Test
  void tellsWhyAnAccountWasNotLinked() {
    when(link.execute(any(), any(), any(), any()))
        .thenReturn(LinkOutcome.ACCOUNT_IN_USE)
        .thenReturn(LinkOutcome.LINKED);
    String administrator = TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));

    var refused = api.put(PATH, administrator, Map.of(), BODY);

    assertThat(refused.status()).isEqualTo(409);
    assertThat(refused.body()).contains("\"reason\":\"ACCOUNT_IN_USE\"");
    assertThat(api.put(PATH, administrator, Map.of(), BODY).status()).isEqualTo(204);
  }

  @Test
  void isOnlyForAdministrators() {
    var claims = TestAuthority.claims(TestInstallation.INSTITUTION);
    claims.put("roles", List.of("DOC"));
    String teacher = TestAuthority.token(claims);

    assertThat(api.call("GET", "/v1/keycloak-accounts?query=a", teacher).status()).isEqualTo(403);
    assertThat(api.call("GET", "/v1/users?username=a", teacher).status()).isEqualTo(403);
    assertThat(api.call("GET", PATH, teacher).status()).isEqualTo(403);
    assertThat(api.put(PATH, teacher, Map.of(), BODY).status()).isEqualTo(403);
    assertThat(api.call("DELETE", PATH, teacher).status()).isEqualTo(403);
    assertThat(api.call("DELETE", PATH, "").status()).isEqualTo(401);
    verifyNoInteractions(link, unlink);
  }
}
