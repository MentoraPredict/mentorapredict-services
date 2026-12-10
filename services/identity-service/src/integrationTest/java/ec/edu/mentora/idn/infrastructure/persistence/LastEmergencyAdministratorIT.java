package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyFactors;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Verifies that the database keeps at least one emergency administrator who can sign in. */
class LastEmergencyAdministratorIT {
  @Test
  void cannotBeDisabledOrDeleted() {
    try (InvitationDatabase database = new InvitationDatabase()) {
      database.start();
      UUID institution = UUID.randomUUID();
      JdbcEmergencyAccountStore store = new JdbcEmergencyAccountStore(database.jdbc());
      EmergencyAccount first = account("rector").accepted(1);
      EmergencyAccount second = account("inspector");

      TenantContext.set(institution);
      try {
        store.save(institution, first);
        store.save(institution, second);

        assertThatThrownBy(() -> store.save(institution, disabled(first)))
            .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> deleteAsOwner(database, institution, first))
            .isInstanceOf(ServiceUnavailableException.class);
        assertThat(store.find(institution, first.username())).contains(first);

        // With another active administrator the first one can go, and then the other cannot.
        EmergencyAccount other = second.accepted(2);
        store.save(institution, other);
        store.save(institution, disabled(first));
        assertThat(deleteAsOwner(database, institution, first)).isEqualTo(1);
        assertThatThrownBy(() -> store.save(institution, disabled(other)))
            .isInstanceOf(ServiceUnavailableException.class);
        assertThatThrownBy(() -> deleteAsOwner(database, institution, other))
            .isInstanceOf(ServiceUnavailableException.class);
        assertThat(store.find(institution, other.username())).contains(other);
      } finally {
        TenantContext.clear();
      }
    }
  }

  private static EmergencyAccount account(String username) {
    return EmergencyAccount.enrolling(
        UUID.randomUUID(),
        new EmergencyUsername(username),
        new EmergencyFactors("hash", "sealed", 0));
  }

  private static EmergencyAccount disabled(EmergencyAccount account) {
    return new EmergencyAccount(
        account.id(), account.username(), false, account.factors(), account.failures());
  }

  /** The application may not delete accounts at all: only the owner of the table can try. */
  private static int deleteAsOwner(
      InvitationDatabase database, UUID institution, EmergencyAccount account) {
    InstitutionJdbc owner = database.owner();
    return owner.run(
        institution,
        () ->
            owner
                .jdbc()
                .update("delete from idn.emergency_accounts where account_id = ?", account.id()));
  }
}
