package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning.KeycloakInstitutionAccounts.KeycloakUserClient;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What is repeated and what stops the calls when Keycloak fails. */
class KeycloakResilienceTest {
  private final StubKeycloak keycloak = new StubKeycloak();
  private final UUID account = UUID.randomUUID();

  @AfterEach
  void stop() {
    keycloak.close();
  }

  @Test
  void triesAReadTwice() {
    keycloak.answerUser(503, "{}");

    assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);

    // The token, and the account asked for twice.
    assertThat(keycloak.requests()).hasSize(3);
    assertThat(keycloak.requests().get(2)).startsWith("GET /admin/realms/mentora/users/");
  }

  @Test
  void neverRepeatsACallThatChangesSomething() {
    keycloak.answerUser(503, "{}");

    assertThatThrownBy(this::endSessions).isInstanceOf(ServiceUnavailableException.class);

    // The token and one logout.
    assertThat(keycloak.requests()).hasSize(2);
  }

  @Test
  void stopsCallingAKeycloakThatKeepsFailing() {
    keycloak.answerToken(503, "{}");
    for (int call = 0; call < 5; call++) {
      assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);
    }
    assertThat(keycloak.requests()).hasSize(5);
    keycloak.answerToken(200, "{\"access_token\":\"stub-token\"}");

    // The circuit is open: it fails as before, without reaching Keycloak.
    assertThatThrownBy(this::find).isInstanceOf(ServiceUnavailableException.class);
    assertThatThrownBy(this::endSessions).isInstanceOf(ServiceUnavailableException.class);
    assertThat(keycloak.requests()).hasSize(5);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 404, 409})
  void doesNotCountARefusalAgainstKeycloak(int refusal) {
    keycloak.answerToken(refusal, "{}");
    for (int call = 0; call < 8; call++) {
      assertThatThrownBy(this::endSessions).isInstanceOf(RuntimeException.class);
    }

    assertThat(keycloak.requests()).hasSize(8);
  }

  private void find() {
    new KeycloakUserClient(keycloak.settings()).find(account);
  }

  private void endSessions() {
    new KeycloakSessionLogout(keycloak.connections())
        .endSessions(
            new ProviderRef(UUID.randomUUID(), UUID.randomUUID(), ProviderKind.KEYCLOAK),
            account.toString());
  }
}
