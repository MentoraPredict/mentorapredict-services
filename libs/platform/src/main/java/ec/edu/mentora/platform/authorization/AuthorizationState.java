package ec.edu.mentora.platform.authorization;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The values Valkey holds about one token, as the authorization state contract describes them. A
 * missing key is {@code null}.
 */
public record AuthorizationState(
    @Nullable String ready,
    @Nullable String installation,
    @Nullable String userRevokedBefore,
    @Nullable String sessionRevoked,
    @Nullable String institution) {

  private static final Pattern SECONDS = Pattern.compile("[0-9]{1,18}");

  /**
   * Refuses the token when something stored stops it.
   *
   * @throws RefusedTokenException with the reason
   */
  void require(CheckedToken token) {
    // Without the mark nobody vouches for the revocations being complete.
    if (!"1".equals(ready) || installation == null || !isReadable(userRevokedBefore)) {
      throw new RefusedTokenException(TokenRefusal.STATE_UNAVAILABLE);
    }
    if (!token.institutionId().toString().equals(installation)) {
      throw new RefusedTokenException(TokenRefusal.OTHER_INSTITUTION);
    }
    if (isRevoked(token)) {
      throw new RefusedTokenException(TokenRefusal.REVOKED);
    }
    if (!"ACTIVE".equals(institution)) {
      throw new RefusedTokenException(TokenRefusal.INSTITUTION_NOT_ACTIVE);
    }
  }

  private boolean isRevoked(CheckedToken token) {
    return sessionRevoked != null
        || (userRevokedBefore != null && token.issuedAt() <= Long.parseLong(userRevokedBefore));
  }

  private static boolean isReadable(@Nullable String moment) {
    return moment == null || SECONDS.matcher(moment).matches();
  }
}
