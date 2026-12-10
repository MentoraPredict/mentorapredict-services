package ec.edu.mentora.idn.domain.token;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.domain.token.AccessGrant.SignIn;

class AccessGrantTest {
  private final SignIn signIn = new SignIn(UUID.randomUUID(), "propio", List.of("pwd"), "web");

  @Test
  void anInstitutionTokenNeverCarriesAPlatformRole() {
    assertThatThrownBy(
            () ->
                new AccessGrant(
                    UUID.randomUUID(), UUID.randomUUID(), Set.of("ADM", "PLT_ADMIN"), signIn))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aSignInSaysWhoAuthenticatedAndHow() {
    UUID session = UUID.randomUUID();

    assertThatThrownBy(() -> new SignIn(session, " ", List.of("pwd"), "web"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SignIn(session, "propio", List.of(), "web"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
