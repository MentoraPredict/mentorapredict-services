package ec.edu.mentora.idn.infrastructure.keycloak;

import static ec.edu.mentora.idn.infrastructure.keycloak.KeycloakChecks.check;
import static ec.edu.mentora.idn.infrastructure.keycloak.KeycloakProposed.credentials;
import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakProblem;
import java.net.URI;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Each check against a real Keycloak with the realm file of the local environment. */
class KeycloakConnectionCheckIT {
  private static final String CALLBACK = "http://localhost:8081/v1/redirect-sign-ins/callback";

  private static KeycloakTestRealm realm;
  private static KeycloakSettings service;

  @BeforeAll
  static void startKeycloak() {
    realm = KeycloakTestRealm.shared();
    service = realm.serviceAccount();
  }

  @Test
  void acceptsTheRealmOfTheLocalEnvironment() {
    assertThat(check(realm.address(), CALLBACK).check(credentials(service))).isEmpty();
  }

  @Test
  void reportsARealmThatDoesNotExist() {
    var other =
        new KeycloakSettings(
            service.baseUrl(), "missing", service.clientId(), service.clientSecret());

    assertThat(check(realm.address(), CALLBACK).check(credentials(other)))
        .contains(KeycloakProblem.REALM_NOT_FOUND);
  }

  @Test
  void reportsAPublicAddressTheRealmDoesNotName() {
    var proposed = credentials(service, URI.create("https://login.school.example"));

    assertThat(check(realm.address(), CALLBACK).check(proposed))
        .contains(KeycloakProblem.PUBLIC_ADDRESS_MISMATCH);
  }

  @Test
  void reportsAWrongSecret() {
    assertThat(
            check(realm.address(), CALLBACK)
                .check(credentials(realm.serviceAccountWithWrongSecret())))
        .contains(KeycloakProblem.CLIENT_REJECTED);
  }

  @Test
  void reportsAServiceAccountThatCannotManageUsers() {
    var unprivileged = realm.clientWithoutPermissions("test-only-secret");

    assertThat(check(realm.address(), CALLBACK).check(credentials(unprivileged)))
        .contains(KeycloakProblem.MISSING_PERMISSIONS);
  }

  @Test
  void reportsACallbackTheClientDoesNotAllow() {
    assertThat(
            check(realm.address(), "https://elsewhere.example/callback")
                .check(credentials(service)))
        .contains(KeycloakProblem.CALLBACK_NOT_ALLOWED);
  }

  @Test
  void countsTheUsersTheRealmDoesNotHave() {
    String present = realm.createAccountOf(UUID.randomUUID()).toString();

    int absent =
        check(realm.address(), CALLBACK)
            .absent(credentials(service), Set.of(present, UUID.randomUUID().toString()));

    assertThat(absent).isEqualTo(1);
  }
}
