package ec.edu.mentora.idn.domain.account;

import ec.edu.mentora.idn.domain.emergency.FailedAttempts;
import java.time.Instant;
import java.util.Objects;

/** A local account with what is needed to check its password and to lock it. */
public record LocalCredential(LocalAccount account, String passwordHash, FailedAttempts failures) {

  public LocalCredential {
    Objects.requireNonNull(account, "account");
    Objects.requireNonNull(passwordHash, "passwordHash");
    Objects.requireNonNull(failures, "failures");
  }

  public boolean lockedAt(Instant moment) {
    return failures.lockedAt(moment);
  }

  /** One more wrong password in a row. */
  public LocalCredential refused(Instant moment) {
    return new LocalCredential(account, passwordHash, failures.andOneMore(moment));
  }

  /** The password was right: the failures in a row start again. */
  public LocalCredential accepted() {
    return new LocalCredential(account, passwordHash, FailedAttempts.none());
  }

  /** The password the person chose, which replaces the previous one. */
  public LocalCredential withChosenPassword(String hash) {
    return new LocalCredential(
        new LocalAccount(account.userId(), account.username(), false), hash, FailedAttempts.none());
  }

  /** The hash is never printed. */
  @Override
  public String toString() {
    return "LocalCredential[account=" + account + "]";
  }
}
