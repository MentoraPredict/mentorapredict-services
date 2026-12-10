package ec.edu.mentora.idn.domain.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SessionSourceTest {
  private static final SessionSource KEYCLOAK = SessionSource.of(ProviderKind.KEYCLOAK, Set.of());

  @Test
  void aPasswordAloneDoesNotAdmitAnAdministrator() {
    assertThat(SessionSource.OWN_PASSWORD.admits(List.of("DOC"))).isTrue();
    assertThat(SessionSource.OWN_PASSWORD.admits(List.of("DOC", "ADM"))).isFalse();
    assertThat(SessionSource.OWN_PASSWORD.admits(List.of("DOC", "ADM"), true)).isTrue();
    assertThat(SessionSource.OWN_PASSWORD.admits(List.of("ADM", "PLT_ADMIN"), true)).isFalse();
  }

  @Test
  void keycloakAnswersForItsOwnSecondFactor() {
    assertThat(KEYCLOAK.admits(List.of("ADM"))).isTrue();
    assertThat(KEYCLOAK.admits(List.of("PLT_ADMIN"))).isFalse();
  }

  @Test
  void saysWhichProviderAndMethodsTheTokenNames() {
    assertThat(SessionSource.OWN_PASSWORD.identityProvider()).isEqualTo("propio");
    assertThat(KEYCLOAK.identityProvider()).isEqualTo("keycloak");
    assertThat(KEYCLOAK.authenticationMethods()).containsExactly("pwd");
    assertThat(
            SessionSource.of(ProviderKind.KEYCLOAK, Set.of("pwd", "otp")).authenticationMethods())
        .containsExactly("otp", "pwd");
  }

  @Test
  void noSessionIsOpenedWithTheEmergencyKind() {
    assertThatThrownBy(() -> new SessionSource(ProviderKind.LOCAL_EMERGENCY, List.of("pwd")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
