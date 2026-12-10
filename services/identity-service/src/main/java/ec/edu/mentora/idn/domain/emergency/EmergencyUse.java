package ec.edu.mentora.idn.domain.emergency;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;

/** One attempt to use an emergency account, kept for audit. It never holds a credential. */
public record EmergencyUse(
    EmergencyUsername username, @Nullable UUID accountId, Action action, Outcome outcome) {

  /** What was attempted. */
  public enum Action {
    ENROL,
    ACTIVATE,
    SIGN_IN
  }

  /** How it ended. */
  public enum Outcome {
    ACCEPTED,
    REFUSED,
    LOCKED
  }

  public EmergencyUse {
    Objects.requireNonNull(username, "username");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(outcome, "outcome");
  }

  /** An attempt to choose the password and second factor of an account. */
  public static EmergencyUse enrolment(
      EmergencyUsername username, @Nullable UUID accountId, Outcome outcome) {
    return new EmergencyUse(username, accountId, Action.ENROL, outcome);
  }
}
