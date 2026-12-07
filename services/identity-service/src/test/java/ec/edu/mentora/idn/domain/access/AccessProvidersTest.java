package ec.edu.mentora.idn.domain.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.KEYCLOAK;
import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccessProvidersTest {
  private final AccessProvider google = new AccessProvider(UUID.randomUUID(), OIDC, "Google", true);
  private final AccessProvider microsoft =
      new AccessProvider(UUID.randomUUID(), OIDC, "Microsoft", false);
  private final AccessProviders providers = new AccessProviders(List.of(google, microsoft));

  @Test
  void startsWithTheKeycloakAccountsUnderAStableIdentifier() {
    UUID institution = UUID.randomUUID();

    AccessProviders initial = AccessProviders.initial(institution);

    assertThat(initial).isEqualTo(AccessProviders.initial(institution));
    assertThat(initial).isNotEqualTo(AccessProviders.initial(UUID.randomUUID()));
    assertThat(initial.providers())
        .singleElement()
        .extracting(AccessProvider::kind)
        .isEqualTo(KEYCLOAK);
    assertThat(initial.hasEnabledProvider()).isTrue();
  }

  @Test
  void keepsTwoProvidersOfOneKindInTheOrderAsked() {
    AccessProviders arranged =
        providers
            .arrange(
                List.of(
                    new ProviderSetting(microsoft.id(), true),
                    new ProviderSetting(google.id(), false)))
            .orElseThrow();

    assertThat(arranged.providers())
        .containsExactly(microsoft.withEnabled(true), google.withEnabled(false));
  }

  @Test
  void anArrangementNamesEveryProviderExactlyOnce() {
    ProviderSetting first = new ProviderSetting(google.id(), true);

    assertThat(providers.arrange(List.of(first))).isEmpty();
    assertThat(providers.arrange(List.of(first, first))).isEmpty();
    assertThat(providers.arrange(List.of(first, new ProviderSetting(UUID.randomUUID(), true))))
        .isEmpty();
  }

  @Test
  void namesAreUniqueIgnoringCase() {
    assertThat(providers.hasName(" GOOGLE ")).isTrue();
    AccessProvider repeated = new AccessProvider(UUID.randomUUID(), OIDC, "google", false);
    assertThatThrownBy(() -> new AccessProviders(List.of(google, repeated)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void keepsFromOneToTwentyProviders() {
    assertThatThrownBy(() -> new AccessProviders(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "two\nlines"})
  void aNameIsShortAndInOneLine(String name) {
    assertThatThrownBy(() -> new AccessProvider(UUID.randomUUID(), OIDC, name, false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theEmergencyAccountIsNotAConfigurableProvider() {
    assertThatThrownBy(
            () ->
                new AccessProvider(
                    UUID.randomUUID(), ProviderKind.LOCAL_EMERGENCY, "Emergency", true))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
