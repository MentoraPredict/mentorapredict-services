package ec.edu.mentora.idn.domain.account;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** The user name of a local account as someone types it. */
public final class LocalUsername {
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
