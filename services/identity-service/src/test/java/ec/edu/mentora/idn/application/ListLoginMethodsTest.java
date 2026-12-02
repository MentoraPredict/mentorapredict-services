package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.domain.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.AccessProvider;
import ec.edu.mentora.idn.domain.AccessProviders;
import ec.edu.mentora.idn.domain.ProviderKind;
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
  void anInstitutionThatNeverSavedOffersItsKeycloakAccounts() {
    assertThat(list.execute(institution)).containsExactly(keycloak);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.goDown();

    assertThatThrownBy(() -> list.execute(institution)).isInstanceOf(IllegalStateException.class);
  }
}
