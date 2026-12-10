package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.session.UserSession.SessionRevocation.UserRevocation;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The revocations to publish, read with the permissions of the application. */
class RecentRevocationsIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void readsOnlyTheRevocationsNewerThanTheMoment() {
    UUID institution = UUID.randomUUID();
    UUID account = UUID.randomUUID();
    InstitutionJdbc db = DATABASE.jdbc();
    DATABASE.seed(db, institution, UUID.randomUUID(), account);
    Instant revoked = Instant.ofEpochSecond(Instant.now().getEpochSecond());
    var recent = new JdbcRecentRevocations(db);

    TenantContext.set(institution);
    try {
      new JdbcSessionRevocationStore(db).revoke(institution, account, revoked);

      assertThat(recent.revokedAfter(institution, revoked.minusSeconds(600)))
          .extracting(UserRevocation::userId)
          .containsExactly(account);
      assertThat(recent.revokedAfter(institution, revoked)).isEmpty();
    } finally {
      TenantContext.clear();
    }
  }
}
