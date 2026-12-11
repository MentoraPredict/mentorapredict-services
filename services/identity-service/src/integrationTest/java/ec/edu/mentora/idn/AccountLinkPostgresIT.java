package ec.edu.mentora.idn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.account.KeycloakAccount.AccountLink;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountCreationStore.JdbcAccountLinkRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Account links against real PostgreSQL: uniqueness, isolation and transactions. */
@IdentityIntegrationTest
class AccountLinkPostgresIT {
  @Autowired private JdbcAccountLinkRepository repository;
  @Autowired private TenantDatabase database;

  private final UUID tenant = UUID.randomUUID();
  private final UUID otherTenant = UUID.randomUUID();
  private final AccountLink link = new AccountLink(tenant, UUID.randomUUID(), UUID.randomUUID());

  @Test
  void savingRequiresTheTenantOfTheLink() {
    assertThatThrownBy(() -> repository.saveIfAbsent(link))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () -> database.withTenantContext(otherTenant, () -> repository.saveIfAbsent(link)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void linksAreUniquePerPersonAndAccountInsideAnInstitution() {
    assertThat(saveAs(link)).isTrue();
    assertThat(saveAs(link)).isFalse();
    assertThat(saveAs(new AccountLink(tenant, link.personId(), UUID.randomUUID()))).isFalse();
    assertThat(saveAs(new AccountLink(tenant, UUID.randomUUID(), link.keycloakUserId()))).isFalse();
    assertThat(saveAs(new AccountLink(otherTenant, link.personId(), link.keycloakUserId())))
        .isTrue();
  }

  @Test
  void linksAreVisibleOnlyToTheirInstitution() {
    assertThat(saveAs(link)).isTrue();
    UUID person = link.personId();

    assertThat(database.countLinks(person)).isZero();
    assertThat(database.asTenant(tenant, () -> database.countLinks(person))).isEqualTo(1);
    assertThat(database.asTenant(otherTenant, () -> database.countLinks(person))).isZero();
    assertThatThrownBy(() -> database.asTenant(tenant, () -> database.insertRow(otherTenant)))
        .hasStackTraceContaining("row-level security");
  }

  @Test
  void linkRollsBackWithTheTransactionOfTheCaller() {
    assertThatThrownBy(
            () ->
                database.withTenantContext(
                    tenant,
                    () -> {
                      database.inTransaction(this::saveAndFail);
                      return true;
                    }))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("rollback test");

    assertThat(database.asTenant(tenant, () -> database.countLinks(link.personId()))).isZero();
  }

  @Test
  void rejectsATransactionOfAnotherInstitution() {
    assertThatThrownBy(
            () ->
                database.withTenantContext(
                    tenant,
                    () -> database.asTenant(otherTenant, () -> repository.saveIfAbsent(link))))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("another tenant");
  }

  private void saveAndFail() {
    assertThat(repository.saveIfAbsent(link)).isTrue();
    throw new IllegalStateException("rollback test");
  }

  private boolean saveAs(AccountLink candidate) {
    return database.withTenantContext(
        candidate.institutionId(), () -> repository.saveIfAbsent(candidate));
  }
}
