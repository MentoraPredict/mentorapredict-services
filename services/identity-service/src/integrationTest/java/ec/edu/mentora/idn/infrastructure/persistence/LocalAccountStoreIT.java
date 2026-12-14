package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.account.PersonName;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies the local accounts against PostgreSQL and its constraints. */
class LocalAccountStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  private final UUID institution = UUID.randomUUID();
  private final LocalAccountFixture accounts = new LocalAccountFixture(DATABASE, institution);

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @AfterEach
  void clear() {
    TenantContext.clear();
  }

  @Test
  void aNewUserIsAnnouncedAndHasNoKeycloakAccount() {
    TenantContext.set(institution);
    UUID person = UUID.randomUUID();

    UUID user = accounts.createFor(person).userId();

    assertThat(accounts.count("idn.account_outbox where account_id = ?", user)).isEqualTo(1);
    assertThat(accounts.count("idn.account_invitations where person_id = ?", person)).isZero();
    assertThat(
            accounts.count(
                "idn.institution_users where person_id = ? and keycloak_user_id is null", person))
        .isEqualTo(1);
  }

  @Test
  void aUserWithAKeycloakAccountKeepsTheirIdentifier() {
    UUID person = UUID.randomUUID();
    UUID keycloakUser = UUID.randomUUID();
    DATABASE.seed(accounts.db(), institution, person, keycloakUser);
    TenantContext.set(institution);

    assertThat(accounts.createFor(person).userId()).isEqualTo(keycloakUser);
    assertThat(accounts.count("idn.account_outbox where person_id = ?", person)).isEqualTo(1);
  }

  @Test
  void theApplicationCannotDeleteAnAccountOrKeepAPasswordInClear() {
    TenantContext.set(institution);
    UUID user = accounts.createFor(UUID.randomUUID()).userId();

    assertThatThrownBy(() -> accounts.delete(user))
        .rootCause()
        .hasMessageContaining("permission denied");
    assertThatThrownBy(
            () ->
                accounts
                    .store()
                    .create(
                        institution,
                        UUID.randomUUID(),
                        new PersonName("Carla", null, "Vega"),
                        "cvega",
                        "a password in clear text"))
        .isInstanceOf(ServiceUnavailableException.class);
  }
}
