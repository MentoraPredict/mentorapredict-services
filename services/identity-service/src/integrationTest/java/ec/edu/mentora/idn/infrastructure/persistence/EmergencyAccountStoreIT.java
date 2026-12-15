package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyFactors;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Verifies the emergency accounts against PostgreSQL and its row-level security. */
class EmergencyAccountStoreIT {
  @Test
  void keepsAnAccountAndRecordsItsUse() {
    try (InvitationDatabase database = new InvitationDatabase()) {
      database.start();
      UUID institution = UUID.randomUUID();
      JdbcEmergencyAccountStore store = new JdbcEmergencyAccountStore(database.jdbc());
      EmergencyUsername username = new EmergencyUsername("rector");
      EmergencyAccount account =
          EmergencyAccount.enrolling(
              UUID.randomUUID(), username, new EmergencyFactors("hash", "sealed", 0));

      TenantContext.set(institution);
      try {
        store.save(institution, account);
        assertThat(store.find(institution, username)).contains(account);
        assertThat(store.hasActive(institution)).isFalse();
        assertThat(store.isActive(institution, account.id())).isFalse();

        store.save(institution, account.accepted(7));
        store.record(
            institution,
            new EmergencyUse(
                username,
                account.id(),
                EmergencyUse.Action.ACTIVATE,
                EmergencyUse.Outcome.ACCEPTED));
        assertThat(store.hasActive(institution)).isTrue();
        assertThat(store.isActive(institution, account.id())).isTrue();
        assertThat(store.isActive(institution, UUID.randomUUID())).isFalse();
      } finally {
        TenantContext.clear();
      }
      UUID other = UUID.randomUUID();
      TenantContext.set(other);
      try {
        assertThat(store.find(other, username)).isEmpty();
        assertThat(store.isActive(other, account.id())).isFalse();
      } finally {
        TenantContext.clear();
      }
    }
  }
}
