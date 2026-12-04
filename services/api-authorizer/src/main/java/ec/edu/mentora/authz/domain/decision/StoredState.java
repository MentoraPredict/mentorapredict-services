package ec.edu.mentora.authz.domain.decision;

import ec.edu.mentora.authz.domain.token.AccessToken;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The values Valkey holds for one token, as the authorizer contract describes them. A missing key
 * is {@code null}.
 */
public record StoredState(
    @Nullable String ready,
    @Nullable String installation,
    @Nullable String userRevokedBefore,
    @Nullable String sessionRevoked,
    @Nullable String institution) {
  private static final Pattern SECONDS = Pattern.compile("[0-9]{1,18}");

  /** Empty when nothing stored stops the token. */
  public Optional<Reason> refusalOf(AccessToken token) {
    // Without the mark nobody vouches for the revocations being complete.
    if (!"1".equals(ready) || installation == null || !isReadable(userRevokedBefore)) {
      return Optional.of(Reason.STATE_UNAVAILABLE);
    }
    if (!token.institutionId().toString().equals(installation)) {
      return Optional.of(Reason.OTHER_INSTITUTION);
    }
    if (isRevoked(token)) {
      return Optional.of(Reason.REVOKED);
    }
    return "ACTIVE".equals(institution)
        ? Optional.empty()
        : Optional.of(Reason.INSTITUTION_NOT_ACTIVE);
  }

  private boolean isRevoked(AccessToken token) {
    return sessionRevoked != null
        || (userRevokedBefore != null && token.issuedAt() <= Long.parseLong(userRevokedBefore));
  }

  private static boolean isReadable(@Nullable String moment) {
    return moment == null || SECONDS.matcher(moment).matches();
  }
}
