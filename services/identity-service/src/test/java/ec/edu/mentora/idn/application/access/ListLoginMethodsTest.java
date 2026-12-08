package ec.edu.mentora.idn.application.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListLoginMethodsTest {
  private final UUID institution = UUID.randomUUID();
  private final InMemoryProviderStore store = new InMemoryProviderStore();
  private final AccessProvider keycloak =
      AccessProviders.initial(institution).providers().getFirst();
  private final AccessProvider google = new AccessProvider(UUID.randomUUID(), OIDC, "Google", true);
  private boolean oidcAvailable = true;
  private final ListLoginMethods list =
      new ListLoginMethods(
          new ReadAccessProviders(
              store, (id, kind) -> kind == ProviderKind.KEYCLOAK || oidcAvailable));

  @Test
  void offersTheEnabledProvidersInTheConfiguredOrder() {
    store.save(institution, new AccessProviders(List.of(google, keycloak)));

    assertThat(list.execute(institution)).containsExactly(google, keycloak);
  }

  @Test
  void leavesOutWhatIsDisabledOrNoLongerWorks() {
    oidcAvailable = false;
    store.save(institution, new AccessProviders(List.of(google, keycloak)));

    assertThat(list.execute(institution)).containsExactly(keycloak);
  }

  @Test
  void fallsBackToTheKeycloakAccountsWhenNothingWorks() {
    oidcAvailable = false;
    store.save(institution, new AccessProviders(List.of(google, keycloak.withEnabled(false))));

    assertThat(list.execute(institution)).containsExactly(keycloak.withEnabled(false));
  }

  @Test
  void anInstitutionThatNeverSavedOffersItsKeycloakAndLocalAccounts() {
    assertThat(list.execute(institution))
        .containsExactlyElementsOf(AccessProviders.initial(institution).providers());
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.goDown();

    assertThatThrownBy(() -> list.execute(institution))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
