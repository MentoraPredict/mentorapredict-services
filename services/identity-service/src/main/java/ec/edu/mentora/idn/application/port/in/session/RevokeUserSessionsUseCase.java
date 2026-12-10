package ec.edu.mentora.idn.application.port.in.session;

import java.util.UUID;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Ends every session and access token of one user of an institution. */
public interface RevokeUserSessionsUseCase {

  /** Revokes the sessions of the user. Repeating the request is safe. */
  RevokeUserSessionsResult execute(UUID institutionId, UUID userId);

  /** What happened to a request to end the sessions of a user. */
  record RevokeUserSessionsResult(Status status, @Nullable Instant revokedAt) {

    /** The possible outcomes. */
    public enum Status {
      REVOKED,
      USER_NOT_FOUND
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
}
