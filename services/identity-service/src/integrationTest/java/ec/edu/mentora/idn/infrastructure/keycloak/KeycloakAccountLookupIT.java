package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Account lookup against a real Keycloak with the service account of the realm file. */
class KeycloakAccountLookupIT {
  private static KeycloakTestRealm realm;
  private static KeycloakAccountLookup lookup;

  private final UUID institution = UUID.randomUUID();

  @BeforeAll
  static void startKeycloak() {
    realm = new KeycloakTestRealm();
    lookup = new KeycloakAccountLookup(realm.serviceAccount());
  }

  @AfterAll
  static void stopKeycloak() {
    realm.close();
  }

  @Test
  void confirmsAnAccountOnlyForItsInstitution() {
    UUID account = realm.createAccountOf(institution);

    assertThat(lookup.existsInInstitution(institution, account)).isTrue();
    assertThat(lookup.existsInInstitution(UUID.randomUUID(), account)).isFalse();
  }

  @Test
  void rejectsAnAccountWithoutInstitution() {
    UUID account = realm.createAccountWithoutInstitution();

    assertThat(lookup.existsInInstitution(institution, account)).isFalse();
  }

  @Test
  void rejectsAnAccountThatDoesNotExist() {
    assertThat(lookup.existsInInstitution(institution, UUID.randomUUID())).isFalse();
  }

  @Test
  void failsWithAWrongClientSecret() {
    UUID account = realm.createAccountOf(institution);
    var rejected = new KeycloakAccountLookup(realm.serviceAccountWithWrongSecret());

    assertThatThrownBy(() -> rejected.existsInInstitution(institution, account))
        .isInstanceOf(IllegalStateException.class);
  }
}
