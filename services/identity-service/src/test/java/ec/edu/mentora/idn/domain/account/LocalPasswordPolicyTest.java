package ec.edu.mentora.idn.domain.account;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.account.LocalCredential.LocalPasswordPolicy;
import org.junit.jupiter.api.Test;

class LocalPasswordPolicyTest {

  @Test
  void asksForEightToOneHundredAndTwentyEightCharacters() {
    assertThat(accepts("a".repeat(7))).isFalse();
    assertThat(accepts("a".repeat(8))).isTrue();
    assertThat(accepts("a".repeat(128))).isTrue();
    assertThat(accepts("a".repeat(129))).isFalse();
  }

  @Test
  void refusesAPasswordThatCarriesTheUserNameInAnyCase() {
    assertThat(accepts("mi-MJPerez-2026")).isFalse();
    assertThat(accepts("mi-perez-2026")).isTrue();
  }

  private static boolean accepts(String password) {
    return LocalPasswordPolicy.acceptable(password.toCharArray(), "mjperez");
  }
}
