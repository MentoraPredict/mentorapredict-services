package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies that existing accounts become users with an external identity. */
class UserIdentityMigrationIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startBeforeTheUsers() {
    DATABASE.startAt("8");
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void existingAccountsKeepWorkingAndUnknownIdentitiesGetNothing() {
    UUID institution = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, UUID.randomUUID(), account);

    DATABASE.migrateTo("latest");

    UUID ownAccounts = AccessProviders.ownAccountsId(institution);
    TenantContext.set(institution);
    try {
      JdbcUserIdentityStore identities = new JdbcUserIdentityStore(DATABASE.jdbc());
      assertThat(identities.findUser(institution, identity(ownAccounts, account)))
          .contains(account);
      assertThat(identities.findUser(institution, identity(ownAccounts, UUID.randomUUID())))
          .isEmpty();
      assertThat(
              new JdbcSessionRevocationStore(DATABASE.jdbc())
                  .revoke(institution, account, Instant.now()))
          .isPresent();
    } finally {
      TenantContext.clear();
    }
  }

  private static ExternalIdentity identity(UUID provider, UUID subject) {
    return new ExternalIdentity(provider, subject.toString());
  }
}
