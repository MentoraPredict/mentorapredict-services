package ec.edu.mentora.idn.domain.account;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A user as the list of users of the institution shows them. The names and the photo are only known
 * when somebody gave them: an administrator account or a new Keycloak account may have none.
 */
public record DirectoryUser(
    UUID userId,
    @Nullable String username,
    Profile profile,
    ProviderKind method,
    boolean active,
    List<String> roles) {

  public DirectoryUser {
    roles = List.copyOf(roles);
  }

  /** The names and the photo of a user, each one absent when it is not known. */
  public record Profile(
      @Nullable String firstName,
      @Nullable String secondName,
      @Nullable String surname,
      @Nullable String picture) {}

  /**
   * What an administrator asks to be kept of a user. A photo that is {@code null} leaves the one
   * there is, and an empty one removes it.
   */
  public record ProfileChange(PersonName name, @Nullable String picture) {

    /** The most characters of a photo: a small square as JPEG takes about 30 000. */
    public static final int MAX_PICTURE_LENGTH = 200_000;

    private static final Pattern SOURCE =
        Pattern.compile(
            "(?:https://[^/\\s]\\S*|data:image/(?:png|jpeg|webp);base64,[A-Za-z0-9+/]+={0,2})",
            Pattern.CASE_INSENSITIVE);

    public ProfileChange {
      if (picture != null && !picture.isEmpty() && !isPictureSource(picture)) {
        throw new IllegalArgumentException("A photo is an https address or a small image");
      }
    }

    private static boolean isPictureSource(String value) {
      return value.length() <= MAX_PICTURE_LENGTH && SOURCE.matcher(value).matches();
    }

    /** The profile the user has once this change is applied to the one they had. */
    public Profile applyTo(Profile current) {
      String kept = picture == null ? current.picture() : picture.isEmpty() ? null : picture;
      return new Profile(name.first(), name.second(), name.surname(), kept);
    }
  }
}
