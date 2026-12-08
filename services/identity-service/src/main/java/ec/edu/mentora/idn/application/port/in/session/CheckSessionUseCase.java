package ec.edu.mentora.idn.application.port.in.session;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Tells whether the sessions of a user were ended after a token was issued. */
public interface CheckSessionUseCase {

  /**
   * Whether a token of the user issued at that moment must be rejected.
   *
   * @throws IllegalStateException when the revocations cannot be read
   */
  boolean isRevoked(UUID institutionId, UUID userId, @Nullable Instant issuedAt);
}
