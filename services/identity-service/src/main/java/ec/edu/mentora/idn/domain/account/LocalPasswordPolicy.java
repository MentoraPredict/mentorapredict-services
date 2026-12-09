package ec.edu.mentora.idn.domain.account;

import java.util.Locale;

/**
 * What a password a person chooses for their local account must be. Length is what is asked:
 * composition rules lead to predictable passwords. It cannot contain the user name, which anybody
 * who knows the names of the person can guess. The upper limit bounds the work of hashing it.
 */
public final class LocalPasswordPolicy {
  public static final int MIN_LENGTH = 8;
  public static final int MAX_LENGTH = 128;

  private LocalPasswordPolicy() {}

  public static boolean acceptable(char[] password, String username) {
    return password.length >= MIN_LENGTH
        && password.length <= MAX_LENGTH
        && !new String(password).toLowerCase(Locale.ROOT).contains(username);
  }
}
