package ec.edu.mentora.idn.domain.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.KEYCLOAK;
import static ec.edu.mentora.idn.domain.access.ProviderKind.LOCAL;
import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.AccessProviders.ProviderSetting;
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
  void startsWithTheLocalAndKeycloakAccountsUnderStableIdentifiers() {
    UUID institution = UUID.randomUUID();

    AccessProviders initial = AccessProviders.initial(institution);

    assertThat(initial).isEqualTo(AccessProviders.initial(institution));
    assertThat(initial).isNotEqualTo(AccessProviders.initial(UUID.randomUUID()));
    assertThat(initial.providers())
        .extracting(AccessProvider::kind)
        .containsExactly(LOCAL, KEYCLOAK);
    assertThat(initial.hasEnabledProvider()).isTrue();
  }

  @Test
  void keepsTwoProvidersOfOneKindInTheOrderAsked() {
    AccessProviders arranged =
        providers
            .apply(
                change(
                    new ProviderSetting(microsoft.id(), true),
                    new ProviderSetting(google.id(), false)))
            .orElseThrow();

    assertThat(arranged.providers())
        .containsExactly(microsoft.withEnabled(true), google.withEnabled(false));
  }

  @Test
  void anArrangementNamesEveryProviderExactlyOnce() {
    ProviderSetting first = new ProviderSetting(google.id(), true);

    assertThat(providers.apply(change(first))).isEmpty();
    assertThat(providers.apply(change(first, first))).isEmpty();
    assertThat(providers.apply(change(first, new ProviderSetting(UUID.randomUUID(), true))))
        .isEmpty();
  }

  @Test
  void anInstitutionHasOneProviderOfLocalAccounts() {
    AccessProvider local = new AccessProvider(UUID.randomUUID(), LOCAL, "Local", false);
    AccessProvider other = new AccessProvider(UUID.randomUUID(), LOCAL, "More local", false);

    assertThat(new AccessProviders(List.of(local, google)).hasLocalAccounts()).isTrue();
    assertThat(providers.hasLocalAccounts()).isFalse();
    assertThatThrownBy(() -> new AccessProviders(List.of(local, other)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static AccessProviderChange change(ProviderSetting... settings) {
    return new AccessProviderChange(List.of(settings), false);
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
