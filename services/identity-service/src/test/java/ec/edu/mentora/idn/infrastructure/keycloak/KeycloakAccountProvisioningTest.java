package ec.edu.mentora.idn.infrastructure.keycloak;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.out.provider.UserProvisioningPort.NewUser;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** An existing account is accepted only while it still belongs to the person and institution. */
class KeycloakAccountProvisioningTest {
  private static final String EMAIL = "person@example.test";

  private final StubKeycloak keycloak = new StubKeycloak();
  private final UUID institution = UUID.randomUUID();
  private final UUID person = UUID.randomUUID();
  private final UUID account = UUID.randomUUID();

  @AfterEach
  void stop() {
    keycloak.close();
  }

  @Test
  void matchesTheAccountOfThePersonInTheInstitution() {
    answerUserWithInstitutions("\"" + institution + "\"");

    assertThat(matches()).isTrue();
  }

  @Test
  void rejectsAnAccountOfAnotherInstitution() {
    answerUserWithInstitutions("\"" + UUID.randomUUID() + "\"");

    assertThat(matches()).isFalse();
  }

  @Test
  void rejectsAnAccountWithMoreThanOneInstitution() {
    answerUserWithInstitutions("\"" + institution + "\",\"" + UUID.randomUUID() + "\"");

    assertThat(matches()).isFalse();
  }

  @Test
  void rejectsAnAccountWithoutInstitution() {
    answerUserWithInstitutions("");

    assertThat(matches()).isFalse();
  }

  @Test
  void rejectsAnAccountThatDoesNotExist() {
    assertThat(matches()).isFalse();
  }

  private boolean matches() {
    return new KeycloakAccountProvisioning(keycloak.connections())
        .holds(
            new ProviderRef(institution, UUID.randomUUID(), ProviderKind.KEYCLOAK),
            new NewUser(person, EMAIL),
            account.toString());
  }

  private void answerUserWithInstitutions(String values) {
    keycloak.answerUser(
        200,
        "{\"id\":\""
            + account
            + "\",\"username\":\"mp-"
            + institution
            + "-"
            + person
            + "\",\"email\":\""
            + EMAIL
            + "\",\"attributes\":{\"tid\":["
            + values
            + "]}}");
  }
}
