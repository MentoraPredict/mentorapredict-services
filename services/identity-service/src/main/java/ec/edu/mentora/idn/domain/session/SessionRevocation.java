package ec.edu.mentora.idn.domain.session;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import java.util.UUID;

/** The end of every session a user had in an institution up to one moment. */
public record SessionRevocation(Instant revokedBefore) {
  public SessionRevocation {
    Objects.requireNonNull(revokedBefore, "revokedBefore");
  }

  /**
   * Tells whether a token issued at that moment is no longer accepted. A token that does not say
   * when it was issued cannot prove it is newer, so it is not accepted either.
   */
  public boolean covers(@Nullable Instant issuedAt) {
    return issuedAt == null || !issuedAt.isAfter(revokedBefore);
  }

  /** The revocation in force for one user. */
  public record UserRevocation(UUID userId, SessionRevocation revocation) {

    public UserRevocation {
      Objects.requireNonNull(userId, "userId");
      Objects.requireNonNull(revocation, "revocation");
    }
  }
}
