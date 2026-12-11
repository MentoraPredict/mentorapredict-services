package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeycloakSessionLogoutTest {
  private final StubKeycloak keycloak = new StubKeycloak();
  private final UUID account = UUID.randomUUID();

  @AfterEach
  void stop() {
    keycloak.close();
  }

  @Test
  void endsTheSessionsWithTheServiceAccount() {
    keycloak.answerUser(204, "");

    logout();

    assertThat(keycloak.requests()).hasSize(2);
    assertThat(keycloak.requests().get(1))
        .startsWith("POST /admin/realms/mentora/users/" + account + "/logout Bearer stub-token");
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 302, 401, 403, 404, 500, 503})
  void failsUnlessKeycloakConfirms(int status) {
    keycloak.answerUser(status, "{}");

    assertThatThrownBy(this::logout).isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void failsWhenTheServiceAccountCannotGetAToken() {
    keycloak.answerToken(401, "{}");

    assertThatThrownBy(this::logout).isInstanceOf(ServiceUnavailableException.class);
    assertThat(keycloak.requests()).hasSize(1);
  }

  private void logout() {
    new KeycloakSessionLogout(keycloak.connections())
        .endSessions(
            new ProviderRef(UUID.randomUUID(), UUID.randomUUID(), ProviderKind.KEYCLOAK),
            account.toString());
  }
}
