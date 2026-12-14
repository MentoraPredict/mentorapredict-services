package ec.edu.mentora.idn.application.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AddResult;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.AddStatus;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderUseCase.ConfigureStatus;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.AccessProviders.ProviderSetting;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@SuppressWarnings("java:S2187") // Its tests are in the @Nested classes.
class ManageAccessProvidersTest {

  private final UUID institution = UUID.randomUUID();
  private final InMemoryProviderStore store = new InMemoryProviderStore();
  private final AccessProvider keycloak = AccessProviders.keycloakAccounts(institution);
  private boolean oidcAvailable = true;
  private final ManageAccessProviders providers =
      new ManageAccessProviders(
          store, (id, kind) -> kind == ProviderKind.KEYCLOAK || oidcAvailable);

  @Nested
  class Adding {

    @Test
    void addsTwoProvidersOfOneKindAfterTheKeycloakAccountsWithoutOfferingThem() {
      providers.register(institution, OIDC, "Google");

      AddResult result = providers.register(institution, OIDC, "Microsoft");

      assertThat(result.status()).isEqualTo(AddStatus.ADDED);
      assertThat(store.find(institution).orElseThrow().providers())
          .extracting(AccessProvider::name, AccessProvider::enabled)
          .containsExactly(
              tuple("Cuentas locales", true),
              tuple("Keycloak", true),
              tuple("Google", false),
              tuple("Microsoft", false));
    }

    @Test
    void saysWhetherTheKindCanBeUsed() {
      oidcAvailable = false;

      assertThat(providers.register(institution, OIDC, "Google").provider())
          .extracting(AccessProviderView::available)
          .isEqualTo(false);
      assertThat(providers.register(institution, ProviderKind.KEYCLOAK, "Second realm").provider())
          .extracting(AccessProviderView::available)
          .isEqualTo(true);
    }

    @Test
    void refusesANameAlreadyUsed() {
      assertThat(providers.register(institution, OIDC, "keyCLOAK").status())
          .isEqualTo(AddStatus.NAME_TAKEN);
      assertThat(store.find(institution)).isEmpty();
    }

    @Test
    void refusesAnInvalidProviderAndTheEmergencyAccount() {
      assertThat(providers.register(institution, OIDC, " ").status()).isEqualTo(AddStatus.INVALID);
      assertThat(
              providers.register(institution, ProviderKind.LOCAL_EMERGENCY, "Emergency").status())
          .isEqualTo(AddStatus.INVALID);
    }

    @Test
    void addsTheLocalAccountsOnlyOnce() {
      store.save(institution, new AccessProviders(List.of(keycloak)));

      assertThat(providers.register(institution, ProviderKind.LOCAL, "Locales").status())
          .isEqualTo(AddStatus.ADDED);
      assertThat(providers.register(institution, ProviderKind.LOCAL, "Otras cuentas").status())
          .isEqualTo(AddStatus.LOCAL_ACCOUNTS_PRESENT);
    }

    @Test
    void stopsAtTheMaximum() {
      for (int number = 1; number < AccessProviders.MAX_PROVIDERS - 1; number++) {
        providers.register(institution, OIDC, "Provider " + number);
      }

      assertThat(providers.register(institution, OIDC, "One more").status())
          .isEqualTo(AddStatus.LIMIT_REACHED);
    }

    @Test
    void aStorageFailureIsNotHidden() {
      store.goDown();

      assertThatThrownBy(() -> providers.register(institution, OIDC, "Google"))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }

  @Nested
  class Configuring {

    private final AccessProvider google =
        new AccessProvider(UUID.randomUUID(), OIDC, "Google", false);

    @BeforeEach
    void saveTwoProviders() {
      store.save(institution, new AccessProviders(List.of(keycloak, google)));
    }

    @Test
    void savesTheOrderAndWhatIsOffered() {
      assertThat(save(setting(google, true), setting(keycloak, false)))
          .isEqualTo(ConfigureStatus.SAVED);
      assertThat(saved()).containsExactly(google.withEnabled(true), keycloak.withEnabled(false));
    }

    @Test
    void refusesToLeaveNoProviderOffered() {
      assertThat(save(setting(keycloak, false), setting(google, false)))
          .isEqualTo(ConfigureStatus.LAST_ACTIVE_PROVIDER);
      assertThat(saved()).containsExactly(keycloak, google);
    }

    @Test
    void refusesToOfferAProviderThatCannotBeUsed() {
      oidcAvailable = false;

      assertThat(save(setting(keycloak, true), setting(google, true)))
          .isEqualTo(ConfigureStatus.PROVIDER_UNAVAILABLE);
      assertThat(saved()).containsExactly(keycloak, google);
    }

    @Test
    void refusesAListThatDoesNotNameEveryProvider() {
      assertThat(save(setting(keycloak, true))).isEqualTo(ConfigureStatus.INVALID);
    }

    @Test
    void anInstitutionThatNeverSavedCanArrangeItsInitialProviders() {
      UUID other = UUID.randomUUID();
      ProviderSetting[] initial =
          AccessProviders.initial(other).providers().stream()
              .map(provider -> setting(provider, true))
              .toArray(ProviderSetting[]::new);

      assertThat(providers.configure(other, change(initial)).status())
          .isEqualTo(ConfigureStatus.SAVED);
    }

    @Test
    void aStorageFailureIsNotHidden() {
      store.goDown();

      assertThatThrownBy(() -> save(setting(keycloak, true)))
          .isInstanceOf(ServiceUnavailableException.class);
    }

    private ConfigureStatus save(ProviderSetting... settings) {
      return providers.configure(institution, change(settings)).status();
    }

    private AccessProviderChange change(ProviderSetting... settings) {
      return new AccessProviderChange(List.of(settings), false);
    }

    private List<AccessProvider> saved() {
      return store.find(institution).orElseThrow().providers();
    }

    private ProviderSetting setting(AccessProvider provider, boolean enabled) {
      return new ProviderSetting(provider.id(), enabled);
    }
  }

  @Nested
  class LoginMethods {

    private final AccessProvider google =
        new AccessProvider(UUID.randomUUID(), OIDC, "Google", true);

    @Test
    void offersTheEnabledProvidersInTheConfiguredOrder() {
      store.save(institution, new AccessProviders(List.of(google, keycloak)));

      assertThat(providers.loginMethods(institution)).containsExactly(google, keycloak);
    }

    @Test
    void leavesOutWhatIsDisabledOrNoLongerWorks() {
      oidcAvailable = false;
      store.save(institution, new AccessProviders(List.of(google, keycloak)));

      assertThat(providers.loginMethods(institution)).containsExactly(keycloak);
    }

    @Test
    void fallsBackToTheKeycloakAccountsWhenNothingWorks() {
      oidcAvailable = false;
      store.save(institution, new AccessProviders(List.of(google, keycloak.withEnabled(false))));

      assertThat(providers.loginMethods(institution)).containsExactly(keycloak.withEnabled(false));
    }

    @Test
    void anInstitutionThatNeverSavedOffersItsKeycloakAndLocalAccounts() {
      assertThat(providers.loginMethods(institution))
          .containsExactlyElementsOf(AccessProviders.initial(institution).providers());
    }

    @Test
    void aStorageFailureIsNotHidden() {
      store.goDown();

      assertThatThrownBy(() -> providers.loginMethods(institution))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }
}
