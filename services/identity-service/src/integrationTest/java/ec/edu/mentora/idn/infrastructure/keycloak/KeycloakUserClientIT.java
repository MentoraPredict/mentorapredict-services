package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAccountProvisioning.KeycloakInstitutionAccounts.KeycloakUserClient;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Reading accounts in a real Keycloak with the service account of the realm file. */
class KeycloakUserClientIT {
  private static KeycloakTestRealm realm;
  private static KeycloakUserClient users;

  private final UUID institution = UUID.randomUUID();

  @BeforeAll
  static void startKeycloak() {
    realm = KeycloakTestRealm.shared();
    users = new KeycloakUserClient(realm.serviceAccount());
  }

  @Test
  void readsTheInstitutionOfAnAccount() {
    UUID account = realm.createAccountOf(institution);

    assertThat(users.find(account))
        .hasValueSatisfying(
            user -> assertThat(user.attribute("tid")).containsExactly(institution.toString()));
  }

  @Test
  void readsAnAccountWithoutInstitution() {
    UUID account = realm.createAccountWithoutInstitution();

    assertThat(users.find(account))
        .hasValueSatisfying(user -> assertThat(user.attribute("tid")).isEmpty());
  }

  @Test
  void isEmptyForAnAccountThatDoesNotExist() {
    assertThat(users.find(UUID.randomUUID())).isEmpty();
  }

  @Test
  void failsWithAWrongClientSecret() {
    UUID account = realm.createAccountOf(institution);
    var rejected = new KeycloakUserClient(realm.serviceAccountWithWrongSecret());

    assertThatThrownBy(() -> rejected.find(account))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
