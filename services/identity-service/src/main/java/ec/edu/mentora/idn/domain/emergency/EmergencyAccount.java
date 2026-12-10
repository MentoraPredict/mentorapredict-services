package ec.edu.mentora.idn.domain.emergency;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.EmergencyUsername;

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

  /**
   * What proves who an emergency administrator is: the hash of the password, the second factor as it
   * is stored and the last time step whose code was used, so a code works only once.
   */
  public record EmergencyFactors(String passwordHash, String sealedSecondFactor, long lastUsedStep) {

    public EmergencyFactors usedAt(long step) {
      return new EmergencyFactors(passwordHash, sealedSecondFactor, step);
    }

    /** Neither value is ever printed. */
    @Override
    public String toString() {
      return "EmergencyFactors[redacted]";
    }
  }

  /** How many times in a row an account was tried without success, and until when it is locked. */
  public record FailedAttempts(int count, @Nullable Instant lockedUntil) {
    public static final int LIMIT = 5;
    public static final Duration LOCK = Duration.ofMinutes(15);

    public static FailedAttempts none() {
      return new FailedAttempts(0, null);
    }

    public boolean lockedAt(Instant moment) {
      return lockedUntil != null && moment.isBefore(lockedUntil);
    }

    /** One more failure. Reaching the limit locks the account; after a lock the count restarts. */
    public FailedAttempts andOneMore(Instant moment) {
      boolean lockEnded = lockedUntil != null && !lockedAt(moment);
      int failures = (lockEnded ? 0 : count) + 1;
      return new FailedAttempts(failures, failures >= LIMIT ? moment.plus(LOCK) : null);
    }
  }

  /** The name an emergency administrator signs in with, in lowercase. It is not an email address. */
  public record EmergencyUsername(String value) {
    private static final Pattern FORM = Pattern.compile("[a-z0-9][a-z0-9._-]{2,63}");

    public EmergencyUsername {
      if (!FORM.matcher(value).matches()) {
        throw new IllegalArgumentException("Invalid username");
      }
    }

    /** The username as typed, without surrounding spaces or capitals, when it has the right form. */
    public static Optional<EmergencyUsername> read(String typed) {
      String value = typed.strip().toLowerCase(Locale.ROOT);
      return FORM.matcher(value).matches()
          ? Optional.of(new EmergencyUsername(value))
          : Optional.empty();
    }
  }

  /**
   * What a password of an emergency account must be. Length is what is asked: composition rules lead
   * to predictable passwords. The upper limit bounds the work of hashing it.
   */
  public static final class PasswordPolicy {
    public static final int MIN_LENGTH = 14;
    public static final int MAX_LENGTH = 128;

    private PasswordPolicy() {}

    public static boolean acceptable(char[] password) {
      return password.length >= MIN_LENGTH && password.length <= MAX_LENGTH;
    }
  }

  /**
   * A new second factor: how it is stored, and what its owner types or scans into an authenticator
   * application. It is shown once.
   */
  public record SecondFactorEnrollment(String sealed, String secret, String provisioningUri) {
    @Override
    public String toString() {
      return "SecondFactorEnrollment[redacted]";
    }
  }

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
}
