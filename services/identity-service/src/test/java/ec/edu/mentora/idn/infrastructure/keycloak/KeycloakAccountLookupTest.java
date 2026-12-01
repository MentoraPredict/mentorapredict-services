package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeycloakAccountLookupTest {
  private final StubKeycloak keycloak = new StubKeycloak();
  private final UUID institution = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();

  @AfterEach
  void stop() {
    keycloak.close();
  }

  @Test
  void confirmsTheAccountOfTheInstitutionWithTheServiceAccount() {
    answerUserWithInstitutions("\"" + institution + "\"");

    assertThat(lookup()).isTrue();
    assertThat(keycloak.requests()).hasSize(2);
    assertThat(keycloak.requests().get(0))
        .startsWith("POST /realms/mentora/protocol/openid-connect/token")
        .contains("grant_type=client_credentials", "client_id=identity-service")
        .contains("client_secret=" + StubKeycloak.SECRET);
    assertThat(keycloak.requests().get(1))
        .startsWith("GET /admin/realms/mentora/users/" + account + " Bearer stub-token");
  }

  @Test
  void rejectsAnAccountOfAnotherInstitution() {
    answerUserWithInstitutions("\"" + UUID.randomUUID() + "\"");

    assertThat(lookup()).isFalse();
  }

  @Test
  void rejectsAnAccountWithMoreThanOneInstitution() {
    answerUserWithInstitutions("\"" + institution + "\",\"" + UUID.randomUUID() + "\"");

    assertThat(lookup()).isFalse();
  }

  @Test
  void rejectsAnAccountWithoutInstitution() {
    keycloak.answerUser(200, "{\"id\":\"" + account + "\"}");

    assertThat(lookup()).isFalse();
  }

  @Test
  void rejectsAnAccountThatDoesNotExist() {
    assertThat(lookup()).isFalse();
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 404, 500})
  void failsWhenTheServiceAccountCannotGetAToken(int status) {
    keycloak.answerToken(status, "{}");

    assertThatThrownBy(this::lookup).isInstanceOf(IllegalStateException.class);
    assertThat(keycloak.requests()).hasSize(1);
  }

  @ParameterizedTest
  @ValueSource(ints = {302, 401, 403, 500, 503})
  void failsWhenKeycloakCannotAnswerAboutTheAccount(int status) {
    keycloak.answerUser(status, "{}");

    assertThatThrownBy(this::lookup).isInstanceOf(IllegalStateException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{}", "not json", "{\"id\":\"another-account\"}"})
  void failsWhenTheAnswerIsNotTheRequestedAccount(String body) {
    keycloak.answerUser(200, body);

    assertThatThrownBy(this::lookup).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void failsWhenKeycloakIsDown() {
    KeycloakAccountLookup lookup = new KeycloakAccountLookup(keycloak.settings());
    keycloak.close();

    assertThatThrownBy(() -> lookup.existsInInstitution(institution, account))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void settingsNeverPrintTheSecret() {
    assertThat(keycloak.settings().toString()).doesNotContain(StubKeycloak.SECRET);
  }

  private boolean lookup() {
    return new KeycloakAccountLookup(keycloak.settings()).existsInInstitution(institution, account);
  }

  private void answerUserWithInstitutions(String values) {
    keycloak.answerUser(
        200, "{\"id\":\"" + account + "\",\"attributes\":{\"tid\":[" + values + "]}}");
  }
}
