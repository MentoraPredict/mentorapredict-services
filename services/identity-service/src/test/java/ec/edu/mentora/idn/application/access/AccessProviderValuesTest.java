package ec.edu.mentora.idn.application.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.RedirectReturn;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.NewUser;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.ProvisioningOutcome;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessProviderValuesTest {

  @Test
  void thePasswordIsCopiedAndErasedOnClose() {
    char[] typed = "secret".toCharArray();
    PasswordCredentials credentials = new PasswordCredentials("teacher", typed);
    typed[0] = 'X';
    assertThat(credentials.password()).containsExactly('s', 'e', 'c', 'r', 'e', 't');

    credentials.close();

    assertThat(credentials.password()).containsOnly('\0');
  }

  @Test
  void sensitiveValuesAreNotPrinted() {
    assertThat(new PasswordCredentials("teacher", "secret".toCharArray()).toString())
        .doesNotContain("teacher", "secret");
    assertThat(new RedirectReturn("state", Map.of("code", "one-time")).toString())
        .doesNotContain("one-time");
    assertThat(new NewUser(UUID.randomUUID(), "person@example.test").toString())
        .doesNotContain("example.test");
  }

  @Test
  void aProviderAlwaysNamesTheSubject() {
    assertThatThrownBy(() -> new SignInOutcome.Authenticated(" ", Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ProvisioningOutcome.Ready(""))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
