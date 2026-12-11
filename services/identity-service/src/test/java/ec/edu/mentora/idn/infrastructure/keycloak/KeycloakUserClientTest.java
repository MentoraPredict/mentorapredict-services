package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning.KeycloakInstitutionAccounts.KeycloakUserClient;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning.KeycloakUser;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeycloakUserClientTest {
  private final StubKeycloak keycloak = new StubKeycloak();
  private final UUID account = UUID.randomUUID();

  @AfterEach
  void stop() {
    keycloak.close();
  }

  @Test
  void readsTheAccountWithTheServiceAccount() {
    String institution = UUID.randomUUID().toString();
    keycloak.answerUser(
        200, "{\"id\":\"" + account + "\",\"attributes\":{\"tid\":[\"" + institution + "\"]}}");

    assertThat(find())
        .hasValueSatisfying(user -> assertThat(user.attribute("tid")).containsExactly(institution));
    assertThat(keycloak.requests()).hasSize(2);
    assertThat(keycloak.requests().get(0))
        .startsWith("POST /realms/mentora/protocol/openid-connect/token")
        .contains("grant_type=client_credentials", "client_id=identity-service")
        .contains("client_secret=" + StubKeycloak.SECRET);
    assertThat(keycloak.requests().get(1))
        .startsWith("GET /admin/realms/mentora/users/" + account + " Bearer stub-token");
  }

  @Test
  void hasNoValuesForAnAttributeTheAccountLacks() {
    keycloak.answerUser(200, "{\"id\":\"" + account + "\"}");

    assertThat(find()).hasValueSatisfying(user -> assertThat(user.attribute("tid")).isEmpty());
  }

  @Test
  void isEmptyForAnAccountThatDoesNotExist() {
    assertThat(find()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 404, 500})
  void failsWhenTheServiceAccountCannotGetAToken(int status) {
    keycloak.answerToken(status, "{}");

    assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);
    assertThat(keycloak.requests()).hasSize(1);
  }

  @ParameterizedTest
  @ValueSource(ints = {302, 401, 403, 500, 503})
  void failsWhenKeycloakCannotAnswerAboutTheAccount(int status) {
    keycloak.answerUser(status, "{}");

    assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{}", "not json", "{\"id\":\"another-account\"}"})
  void failsWhenTheAnswerIsNotTheRequestedAccount(String body) {
    keycloak.answerUser(200, body);

    assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void failsWhenKeycloakIsDown() {
    KeycloakUserClient users = new KeycloakUserClient(keycloak.settings());
    keycloak.close();

    assertThatThrownBy(() -> users.find(account)).isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void settingsNeverPrintTheSecret() {
    assertThat(keycloak.settings().toString()).doesNotContain(StubKeycloak.SECRET);
  }

  private Optional<KeycloakUser> find() {
    return new KeycloakUserClient(keycloak.settings()).find(account);
  }
}
