package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.access.KeycloakChangeResult;
import ec.edu.mentora.idn.application.port.in.access.ReadKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.application.port.in.access.SaveKeycloakConfigurationUseCase;
import ec.edu.mentora.idn.domain.access.KeycloakConnection;
import ec.edu.mentora.idn.domain.access.KeycloakProblem;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ConfiguredApiTest
class KeycloakConfigurationRoutesTest {
  private static final String PATH = "/v1/keycloak-configuration";
  private static final String BODY =
      "{\"baseUrl\":\"https://internal\",\"publicUrl\":\"https://public\","
          + "\"realm\":\"school\",\"clientId\":\"client\",\"secret\":\"value\"}";

  @Autowired private TestApi api;
  @MockitoBean private ReadKeycloakConfigurationUseCase read;
  @MockitoBean private SaveKeycloakConfigurationUseCase save;

  @Test
  void administratorReadsTheSettingsWithoutTheSecret() {
    when(read.execute(TestInstallation.INSTITUTION))
        .thenReturn(
            Optional.of(
                new KeycloakConnection(
                    URI.create("https://internal"),
                    URI.create("https://public"),
                    "school",
                    "client")));

    var reply = api.call("GET", PATH, administrator());

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("https://public").doesNotContain("secret");
  }

  @Test
  void tellsWhyTheConfigurationWasNotSaved() {
    when(save.execute(any(), any(), anyBoolean(), any()))
        .thenReturn(new KeycloakChangeResult.Refused(KeycloakProblem.CLIENT_REJECTED))
        .thenReturn(new KeycloakChangeResult.ConfirmationNeeded(3));

    var refused = api.put(PATH, administrator(), Map.of(), BODY);
    var unconfirmed = api.put(PATH, administrator(), Map.of(), BODY);

    assertThat(refused.status()).isEqualTo(422);
    assertThat(refused.body()).contains("\"reason\":\"CLIENT_REJECTED\"");
    assertThat(unconfirmed.status()).isEqualTo(409);
    assertThat(unconfirmed.body()).contains("\"accountsThatStopWorking\":3");
  }

  @Test
  void deniesAccessToUnauthenticatedAndNonAdministratorUsers() {
    var claims = TestAuthority.claims(TestInstallation.INSTITUTION);
    claims.put("roles", List.of("DOC"));
    String teacher = TestAuthority.token(claims);

    assertThat(api.call("GET", PATH, "").status()).isEqualTo(401);
    assertThat(api.call("GET", PATH, teacher).status()).isEqualTo(403);
    assertThat(api.call("DELETE", PATH, teacher).status()).isEqualTo(403);
    assertThat(api.put(PATH, teacher, Map.of(), BODY).status()).isEqualTo(403);
    assertThat(api.post(PATH + "/test", teacher, Map.of(), BODY).status()).isEqualTo(403);
    verifyNoInteractions(read, save);
  }

  private static String administrator() {
    return TestAuthority.token(TestAuthority.claims(TestInstallation.INSTITUTION));
  }
}
