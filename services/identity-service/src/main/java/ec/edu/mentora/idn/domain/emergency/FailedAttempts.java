package ec.edu.mentora.idn.domain.emergency;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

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
