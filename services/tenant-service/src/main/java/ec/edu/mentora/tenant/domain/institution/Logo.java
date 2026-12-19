package ec.edu.mentora.tenant.domain.institution;

import java.util.regex.Pattern;

/** What can be the logo of an institution: an https address or a small image as a data URL. */
public final class Logo {

  /** The most characters: a small square image takes about 30 000. */
  public static final int MAX_LENGTH = 200_000;

  private static final Pattern SOURCE =
      Pattern.compile(
          "(?:https://[^/\\s]\\S*|data:image/(?:png|jpeg|webp);base64,[A-Za-z0-9+/]+={0,2})",
          Pattern.CASE_INSENSITIVE);

  private Logo() {}

  /** An empty text is accepted: it removes the logo. */
  public static boolean acceptable(String value) {
    return value.isEmpty() || (value.length() <= MAX_LENGTH && SOURCE.matcher(value).matches());
  }
}
