package ec.edu.mentora.idn.application.port.in.session;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Tells whether a token belongs to sessions that were ended. */
public interface CheckSessionUseCase {

  /**
   * Whether a token of the user must be rejected: it was issued before their sessions were ended,
   * or its session was.
   *
   * @throws ServiceUnavailableException when the revocations cannot be read
   */
  boolean isRevoked(
      UUID institutionId, UUID userId, @Nullable Instant issuedAt, @Nullable UUID sessionId);
}
