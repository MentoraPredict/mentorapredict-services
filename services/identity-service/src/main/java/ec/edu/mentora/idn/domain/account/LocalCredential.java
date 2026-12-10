package ec.edu.mentora.idn.domain.account;

import ec.edu.mentora.idn.domain.emergency.EmergencyAccount.FailedAttempts;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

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

  /**
   * The account identity-service keeps for a user of an institution. A temporary password is one
   * the system gave and the person has not replaced yet.
   */
  public record LocalAccount(UUID userId, String username, boolean temporaryPassword) {
    public LocalAccount {
      Objects.requireNonNull(userId, "userId");
      Objects.requireNonNull(username, "username");
    }
  }

  /** The user name of a local account as someone types it. */
  public static final class LocalUsername {
    private static final int MAX_LENGTH = 72;
    private static final Pattern FORM = Pattern.compile("[a-z]+([1-9][0-9]*)?");

    private LocalUsername() {}

    /** Empty when the text cannot be the user name of any account. */
    public static Optional<String> read(String typed) {
      String username = typed.strip().toLowerCase(Locale.ROOT);
      return username.length() <= MAX_LENGTH && FORM.matcher(username).matches()
          ? Optional.of(username)
          : Optional.empty();
    }
  }

  /**
   * What a password a person chooses for their local account must be. Length is what is asked:
   * composition rules lead to predictable passwords. It cannot contain the user name, which anybody
   * who knows the names of the person can guess. The upper limit bounds the work of hashing it.
   */
  public static final class LocalPasswordPolicy {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 128;

    private LocalPasswordPolicy() {}

    public static boolean acceptable(char[] password, String username) {
      return password.length >= MIN_LENGTH
          && password.length <= MAX_LENGTH
          && !new String(password).toLowerCase(Locale.ROOT).contains(username);
    }
  }

  /** A username and password on their way to be checked. It never prints either of them. */
  public static final class PasswordCredentials implements AutoCloseable {
    private final String username;
    private final char[] password;

    public PasswordCredentials(String username, char[] password) {
      this.username = Objects.requireNonNull(username, "username");
      this.password = password.clone();
    }

    public String username() {
      return username;
    }

    /** A copy of the password; whoever asks for it must erase it after use. */
    public char[] password() {
      return password.clone();
    }

    /** Erases the password kept here. */
    @Override
    public void close() {
      Arrays.fill(password, '\0');
    }

    @Override
    public String toString() {
      return "PasswordCredentials[redacted]";
    }
  }
}
