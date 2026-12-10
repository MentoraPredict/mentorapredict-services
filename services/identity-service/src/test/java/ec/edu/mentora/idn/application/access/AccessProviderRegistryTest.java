package ec.edu.mentora.idn.application.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.port.out.provider.AccessProviderPort;
import ec.edu.mentora.idn.application.port.out.provider.PasswordSignInPort;
import ec.edu.mentora.idn.application.port.out.provider.RedirectSignInPort.SignInOutcome;
import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import ec.edu.mentora.idn.domain.account.LocalCredential.PasswordCredentials;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessProviderRegistryTest {
  private final PasswordSignInPort directory = new TestDirectory();
  private final AccessProviderRegistry registry = new AccessProviderRegistry(List.of(directory));

  @Test
  void findsTheAdapterThatImplementsThePortForTheKind() {
    assertThat(registry.find(ProviderKind.ACTIVE_DIRECTORY, PasswordSignInPort.class))
        .containsSame(directory);
    assertThat(registry.find(ProviderKind.ACTIVE_DIRECTORY, AccessProviderPort.class))
        .containsSame(directory);
  }

  @Test
  void aKindDoesNotOfferWhatItsAdapterDoesNotImplement() {
    assertThat(registry.find(ProviderKind.ACTIVE_DIRECTORY, UserProvisioningPort.class)).isEmpty();
    assertThat(registry.find(ProviderKind.OIDC, PasswordSignInPort.class)).isEmpty();
  }

  @Test
  void twoAdaptersForTheSamePortAndKindAreAMistake() {
    AccessProviderRegistry duplicated =
        new AccessProviderRegistry(List.of(directory, new TestDirectory()));

    assertThatThrownBy(
            () -> duplicated.find(ProviderKind.ACTIVE_DIRECTORY, PasswordSignInPort.class))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void signsInThroughTheAdapterFound() {
    ProviderRef provider =
        new ProviderRef(UUID.randomUUID(), UUID.randomUUID(), ProviderKind.ACTIVE_DIRECTORY);

    try (PasswordCredentials credentials =
        new PasswordCredentials("teacher", "right".toCharArray())) {
      assertThat(
              registry
                  .find(provider.kind(), PasswordSignInPort.class)
                  .orElseThrow()
                  .verify(provider, credentials))
          .isEqualTo(new SignInOutcome.Authenticated("object-1", Set.of("pwd")));
    }
  }

  /** A directory that knows one password. */
  private static final class TestDirectory implements PasswordSignInPort {
    @Override
    public ProviderKind kind() {
      return ProviderKind.ACTIVE_DIRECTORY;
    }

    @Override
    public SignInOutcome verify(ProviderRef provider, PasswordCredentials credentials) {
      return "right".equals(String.valueOf(credentials.password()))
          ? new SignInOutcome.Authenticated("object-1", Set.of("pwd"))
          : new SignInOutcome.Rejected();
    }
  }
}
