package ec.edu.mentora.idn.interfaces.security;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.security.oauth2.jwt.Jwt;

/** The institution of a validated access token: its {@code tid} claim. */
final class InstitutionClaim {
  /** The same lower case form that the realm accepts for the user attribute. */
  private static final Pattern UUID_TEXT =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  private InstitutionClaim() {}

  /** Empty unless the claim is a single text with a UUID. */
  static Optional<UUID> of(Jwt token) {
    return token.getClaims().get("tid") instanceof String text && UUID_TEXT.matcher(text).matches()
        ? Optional.of(UUID.fromString(text))
        : Optional.empty();
  }
}
