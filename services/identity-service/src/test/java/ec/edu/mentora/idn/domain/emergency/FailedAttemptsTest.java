package ec.edu.mentora.idn.domain.emergency;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.PasswordPolicy;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FailedAttemptsTest {
  private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

  @Test
  void theFifthFailureLocksForAWhile() {
    FailedAttempts failures = FailedAttempts.none();
    for (int attempt = 1; attempt < FailedAttempts.LIMIT; attempt++) {
      failures = failures.andOneMore(NOW);
    }
    assertThat(failures.lockedAt(NOW)).isFalse();

    FailedAttempts locked = failures.andOneMore(NOW);

    assertThat(locked.lockedAt(NOW)).isTrue();
    assertThat(locked.lockedAt(NOW.plus(FailedAttempts.LOCK))).isFalse();
  }

  @Test
  void afterALockTheCountStartsAgain() {
    FailedAttempts locked = new FailedAttempts(FailedAttempts.LIMIT, NOW);

    assertThat(locked.andOneMore(NOW.plusSeconds(1)).count()).isEqualTo(1);
  }

  @Test
  void usernamesAreLowercaseAndNotEmailAddresses() {
    assertThat(EmergencyUsername.read("  Rector.Uno "))
        .map(EmergencyUsername::value)
        .contains("rector.uno");
    assertThat(EmergencyUsername.read("a@b.ec")).isEqualTo(Optional.empty());
    assertThat(EmergencyUsername.read("ab")).isEmpty();
  }

  @Test
  void aPasswordIsLongButNotEndless() {
    assertThat(PasswordPolicy.acceptable(new char[PasswordPolicy.MIN_LENGTH - 1])).isFalse();
    assertThat(PasswordPolicy.acceptable(new char[PasswordPolicy.MIN_LENGTH])).isTrue();
    assertThat(PasswordPolicy.acceptable(new char[PasswordPolicy.MAX_LENGTH + 1])).isFalse();
  }
}
