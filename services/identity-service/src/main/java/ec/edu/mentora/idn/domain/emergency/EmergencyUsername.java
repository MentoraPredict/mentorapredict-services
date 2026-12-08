package ec.edu.mentora.idn.domain.emergency;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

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
