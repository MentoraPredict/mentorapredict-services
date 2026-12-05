package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One use of a password or of a session of a local account, as it is audited. Text that cannot be a
 * user name is not kept, because people sometimes type their password there.
 */
public record SignInRecord(
    @Nullable String username, @Nullable UUID userId, Action action, Outcome outcome) {

  public SignInRecord {
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(outcome, "outcome");
  }

  /** What was being done. */
  public enum Action {
    SIGN_IN,
    PASSWORD_CHANGE,
    RENEWAL
  }

  /** How it ended. */
  public enum Outcome {
    ACCEPTED,
    /** The user name or the password was wrong. */
    REFUSED,
    /** The account was locked, so the password was not judged. */
    LOCKED,
    /** The password was right, but the roles of the user ask for a second factor. */
    SECOND_FACTOR_REQUIRED,
    /** The password was right, but it is temporary and no new one came with it. */
    CHANGE_REQUIRED,
    /** A token that renews a session was presented again, so the session was ended. */
    REUSED
  }
}
