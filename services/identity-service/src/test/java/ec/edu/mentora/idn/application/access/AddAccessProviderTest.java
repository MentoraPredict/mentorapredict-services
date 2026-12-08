package ec.edu.mentora.idn.application.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult;
import ec.edu.mentora.idn.application.port.in.access.AddAccessProviderResult.Status;
import ec.edu.mentora.idn.domain.access.AccessProvider;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AddAccessProviderTest {
  private final UUID institution = UUID.randomUUID();
  private final InMemoryProviderStore store = new InMemoryProviderStore();
  private final AddAccessProvider add =
      new AddAccessProvider(store, (id, kind) -> kind == ProviderKind.KEYCLOAK);

  @Test
  void addsTwoProvidersOfOneKindAfterTheKeycloakAccountsWithoutOfferingThem() {
    add.execute(institution, OIDC, "Google");
    AddAccessProviderResult result = add.execute(institution, OIDC, "Microsoft");

    assertThat(result.status()).isEqualTo(Status.ADDED);
    assertThat(store.find(institution).orElseThrow().providers())
        .extracting(AccessProvider::name, AccessProvider::enabled)
        .containsExactly(
            tuple("Cuentas propias", true),
            tuple("Cuentas locales", true),
            tuple("Google", false),
            tuple("Microsoft", false));
  }

  @Test
  void saysWhetherTheKindCanBeUsed() {
    assertThat(add.execute(institution, OIDC, "Google").provider())
        .extracting(AccessProviderView::available)
        .isEqualTo(false);
    assertThat(add.execute(institution, ProviderKind.KEYCLOAK, "Second realm").provider())
        .extracting(AccessProviderView::available)
        .isEqualTo(true);
  }

  @Test
  void refusesANameAlreadyUsed() {
    assertThat(add.execute(institution, OIDC, "cuentas PROPIAS").status())
        .isEqualTo(Status.NAME_TAKEN);
    assertThat(store.find(institution)).isEmpty();
  }

  @Test
  void refusesAnInvalidProviderAndTheEmergencyAccount() {
    assertThat(add.execute(institution, OIDC, " ").status()).isEqualTo(Status.INVALID);
    assertThat(add.execute(institution, ProviderKind.LOCAL_EMERGENCY, "Emergency").status())
        .isEqualTo(Status.INVALID);
  }

  @Test
  void addsTheLocalAccountsOnlyOnce() {
    store.save(
        institution,
        new AccessProviders(List.of(AccessProviders.initial(institution).providers().getFirst())));

    assertThat(add.execute(institution, ProviderKind.LOCAL, "Locales").status())
        .isEqualTo(Status.ADDED);
    assertThat(add.execute(institution, ProviderKind.LOCAL, "Otras cuentas").status())
        .isEqualTo(Status.LOCAL_ACCOUNTS_PRESENT);
  }

  @Test
  void stopsAtTheMaximum() {
    for (int number = 1; number < AccessProviders.MAX_PROVIDERS - 1; number++) {
      add.execute(institution, OIDC, "Provider " + number);
    }

    assertThat(add.execute(institution, OIDC, "One more").status()).isEqualTo(Status.LIMIT_REACHED);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    store.goDown();

    assertThatThrownBy(() -> add.execute(institution, OIDC, "Google"))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
