package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Ends every session and access token of one user of an institution, and tells which ended. */
public interface SessionRevocationUseCase {

  /** Revokes the sessions of the user. Repeating the request is safe. */
  RevokeUserSessionsResult revoke(UUID institutionId, UUID userId);

  /**
   * Whether a token of the user must be rejected: it was issued before their sessions were ended,
   * or its session was.
   *
   * @throws ServiceUnavailableException when the revocations cannot be read
   */
  boolean isRevoked(
      UUID institutionId, UUID userId, @Nullable Instant issuedAt, @Nullable UUID sessionId);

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
