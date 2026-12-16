package ec.edu.mentora.idn.domain.account;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The names of a person, from which the user name of a local account is built: the initial of the
 * first name, the initial of the second one and the first surname. They are also kept in the
 * profile of the user.
 */
public record PersonName(String first, @Nullable String second, String surname) {

  /** Longest name of each part. */
  public static final int MAX_LENGTH = 60;

  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern SEPARATORS = Pattern.compile("[\\s.'’-]+");
  private static final Pattern LETTERS = Pattern.compile("[a-z]+");

  public PersonName {
    first = required(first);
    second = second == null || second.isBlank() ? null : required(second);
    surname = required(surname);
  }

  /**
   * The user name of this person before telling it apart from others: lower case, without accents,
   * with n for ñ and the parts of a compound surname joined.
   */
  public String usernameBase() {
    String middle = second == null ? "" : plain(second).substring(0, 1);
    return plain(first).substring(0, 1) + middle + plain(surname);
  }

  /** The base, followed by the first number from 1 that makes it free when it is taken. */
  public String username(Set<String> taken) {
    String base = usernameBase();
    String candidate = base;
    for (int number = 1; taken.contains(candidate); number++) {
      candidate = base + number;
    }
    return candidate;
  }

  private static String required(String name) {
    String stripped = name.strip();
    if (stripped.length() > MAX_LENGTH || !LETTERS.matcher(plain(stripped)).matches()) {
      throw new IllegalArgumentException("A name has letters a user name can be written with");
    }
    return stripped;
  }

  private static String plain(String name) {
    String decomposed = Normalizer.normalize(name, Normalizer.Form.NFD);
    String unmarked = MARKS.matcher(decomposed).replaceAll("");
    return SEPARATORS.matcher(unmarked).replaceAll("").toLowerCase(Locale.ROOT);
  }

  /** Whether a person is registered in the institution, as of one revision of that fact. */
  public record PersonRegistration(UUID personId, long revision, boolean registered) {
    public PersonRegistration {
      Objects.requireNonNull(personId, "personId");
      if (revision <= 0) {
        throw new IllegalArgumentException("A revision is a positive number");
      }
    }
  }
}
