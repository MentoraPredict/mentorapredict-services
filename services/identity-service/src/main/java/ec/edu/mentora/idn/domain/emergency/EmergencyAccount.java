package ec.edu.mentora.idn.domain.emergency;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An emergency administrator of one institution. It signs in only once it is active, which happens
 * when its owner proves that the second factor works.
 */
public record EmergencyAccount(
    UUID id,
    EmergencyUsername username,
    boolean active,
    EmergencyFactors factors,
    FailedAttempts failures) {
  public EmergencyAccount {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(username, "username");
    Objects.requireNonNull(factors, "factors");
    Objects.requireNonNull(failures, "failures");
  }

  /** An account whose owner has chosen a password and still has to confirm the second factor. */
  public static EmergencyAccount enrolling(
      UUID id, EmergencyUsername username, EmergencyFactors factors) {
    return new EmergencyAccount(id, username, false, factors, FailedAttempts.none());
  }

  public EmergencyAccount refused(Instant moment) {
    return new EmergencyAccount(id, username, active, factors, failures.andOneMore(moment));
  }

  /** Both factors were right: the account is active and that code cannot be used again. */
  public EmergencyAccount accepted(long step) {
    return new EmergencyAccount(id, username, true, factors.usedAt(step), FailedAttempts.none());
  }
}
