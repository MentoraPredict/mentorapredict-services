package ec.edu.mentora.idn.application.port.in.session;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** What happened to a request to end the sessions of a user. */
public record RevokeUserSessionsResult(Status status, @Nullable Instant revokedAt) {

  /** The possible outcomes. */
  public enum Status {
    REVOKED,
    USER_NOT_FOUND,
    UNAVAILABLE
  }

  /** Every token issued up to that moment is rejected and the sessions are closed. */
  public static RevokeUserSessionsResult revoked(Instant revokedAt) {
    return new RevokeUserSessionsResult(Status.REVOKED, revokedAt);
  }

  /** An outcome that carries no moment. */
  public static RevokeUserSessionsResult of(Status status) {
    return new RevokeUserSessionsResult(status, null);
  }
}
