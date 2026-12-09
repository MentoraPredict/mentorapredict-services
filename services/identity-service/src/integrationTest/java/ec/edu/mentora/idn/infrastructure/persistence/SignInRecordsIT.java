package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.account.SignInRecord;
import ec.edu.mentora.idn.domain.account.SignInRecord.Action;
import ec.edu.mentora.idn.domain.account.SignInRecord.Outcome;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The audit of sign-ins with the permissions of the application. */
// A test against a container names more types than a production class.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class SignInRecordsIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();
  private static final String ADDRESS = "203.0.113.7";

  private final UUID institution = UUID.randomUUID();
  private final InstitutionJdbc db = DATABASE.jdbc();
  private final JdbcSignInRecords records = new JdbcSignInRecords(db);

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @BeforeEach
  void asTheInstitution() {
    TenantContext.set(institution);
  }

  @AfterEach
  void clear() {
    TenantContext.clear();
  }

  @Test
  void countsOnlyTheRefusedAttemptsOfThatAddressWithinTheTime() {
    Instant before = Instant.now().minusSeconds(60);
    add(Outcome.REFUSED, ADDRESS);
    add(Outcome.LOCKED, ADDRESS);
    add(Outcome.ACCEPTED, ADDRESS);
    add(Outcome.REFUSED, "198.51.100.9");

    assertThat(records.refusalsFrom(institution, ADDRESS, before)).isEqualTo(2);
    assertThat(records.refusalsFrom(institution, ADDRESS, Instant.now().plusSeconds(60))).isZero();
  }

  @Test
  void theApplicationCannotEraseWhatWasRecorded() {
    add(Outcome.REFUSED, ADDRESS);

    assertThatThrownBy(
            () -> db.run(institution, () -> db.jdbc().update("delete from idn.local_sign_ins")))
        .rootCause()
        .hasMessageContaining("permission denied");
  }

  private void add(Outcome outcome, String address) {
    records.save(institution, new SignInRecord("mjperez", null, Action.SIGN_IN, outcome), address);
  }
}
