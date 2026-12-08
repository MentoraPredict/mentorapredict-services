package ec.edu.mentora.idn.application.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersResult.Status;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderSetting;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigureAccessProvidersTest {
  private final UUID institution = UUID.randomUUID();
  private final InMemoryProviderStore store = new InMemoryProviderStore();
  private final AccessProvider keycloak =
      AccessProviders.initial(institution).providers().getFirst();
  private final AccessProvider google =
      new AccessProvider(UUID.randomUUID(), OIDC, "Google", false);
  private boolean oidcAvailable = true;
  private final ConfigureAccessProviders configure =
      new ConfigureAccessProviders(
          store, (id, kind) -> kind == ProviderKind.KEYCLOAK || oidcAvailable);

  @BeforeEach
  void saveTwoProviders() {
    store.save(institution, new AccessProviders(List.of(keycloak, google)));
  }

  @Test
  void savesTheOrderAndWhatIsOffered() {
    assertThat(save(setting(google, true), setting(keycloak, false))).isEqualTo(Status.SAVED);

    assertThat(saved()).containsExactly(google.withEnabled(true), keycloak.withEnabled(false));
  }

  @Test
  void refusesToLeaveNoProviderOffered() {
    assertThat(save(setting(keycloak, false), setting(google, false)))
        .isEqualTo(Status.LAST_ACTIVE_PROVIDER);

    assertThat(saved()).containsExactly(keycloak, google);
  }

  @Test
  void refusesToOfferAProviderThatCannotBeUsed() {
    oidcAvailable = false;

    assertThat(save(setting(keycloak, true), setting(google, true)))
        .isEqualTo(Status.PROVIDER_UNAVAILABLE);

    assertThat(saved()).containsExactly(keycloak, google);
  }

  @Test
  void refusesAListThatDoesNotNameEveryProvider() {
    assertThat(save(setting(keycloak, true))).isEqualTo(Status.INVALID);
  }

  @Test
  void anInstitutionThatNeverSavedCanArrangeItsInitialProviders() {
    UUID other = UUID.randomUUID();
    ProviderSetting[] initial =
        AccessProviders.initial(other).providers().stream()
            .map(provider -> setting(provider, true))
            .toArray(ProviderSetting[]::new);

    assertThat(configure.execute(other, change(initial)).status()).isEqualTo(Status.SAVED);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.goDown();

    assertThatThrownBy(() -> save(setting(keycloak, true)))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  private Status save(ProviderSetting... settings) {
    return configure.execute(institution, change(settings)).status();
  }

  private static AccessProviderChange change(ProviderSetting... settings) {
    return new AccessProviderChange(List.of(settings), false);
  }

  private List<AccessProvider> saved() {
    return store.find(institution).orElseThrow().providers();
  }

  private static ProviderSetting setting(AccessProvider provider, boolean enabled) {
    return new ProviderSetting(provider.id(), enabled);
  }
}
